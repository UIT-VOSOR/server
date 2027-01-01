package vosor.server.account.application;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.AccountBlockedEvent;
import vosor.server.account.AccountSanctions;
import vosor.server.account.AccountUnblockedEvent;
import vosor.server.account.AccountWarnedEvent;
import vosor.server.account.WarningCause;
import vosor.server.account.WarningNotice;
import vosor.server.account.WarningReason;
import vosor.server.account.WarningRemovedEvent;
import vosor.server.account.application.port.SanctionRepository;
import vosor.server.account.application.port.SanctionRepository.AccountState;
import vosor.server.account.domain.WarningPeriod;
import vosor.server.common.AccountStatus;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;

/**
 * Cảnh cáo, gỡ cảnh cáo, chặn, bỏ chặn (UC37) và thu hồi Verified (UC63).
 *
 * <p>Trạng thái chặn được ưu tiên: cảnh cáo thêm hay gỡ cảnh cáo không làm tổ chức đang bị chặn đổi trạng thái; khi bỏ
 * chặn thì tính lại theo các cảnh cáo còn hiệu lực.
 */
@Service
public class SanctionService implements AccountSanctions {

	private final SanctionRepository sanctions;

	private final ApplicationEventPublisher events;

	SanctionService(SanctionRepository sanctions, ApplicationEventPublisher events) {
		this.sanctions = sanctions;
		this.events = events;
	}

	@Transactional
	public void warn(long accountId, long adminId, WarningNotice notice) {
		warn(accountId, adminId, notice, new WarningCause(WarningReason.MANUAL, null));
	}

	@Override
	@Transactional
	public void warn(long accountId, long adminId, WarningNotice notice, WarningCause cause) {
		issueWarning(accountId, lock(accountId), adminId, notice, cause, now());
	}

	/** Chỉ gỡ được cảnh cáo đang hiệu lực và đã qua 7 ngày (BR34). */
	@Transactional
	public void removeWarning(long accountId, long warningId, long adminId) {
		AccountState account = lock(accountId);
		WarningPeriod warning = sanctions.findWarning(accountId, warningId)
				.orElseThrow(() -> new ResourceNotFoundException("cảnh cáo", warningId));
		Instant now = now();
		if (!warning.isRemovable(now)) {
			// MSG 33
			throw new BusinessException(HttpStatus.CONFLICT, "WARNING_NOT_REMOVABLE",
					"Chỉ gỡ được cảnh cáo đang hiệu lực và đã qua 7 ngày kể từ khi bắt đầu.");
		}
		sanctions.removeWarning(warningId, adminId, now);
		if (account.status() != AccountStatus.BLOCKED) {
			sanctions.changeStatus(accountId, statusByWarnings(accountId, now), now);
		}
		events.publishEvent(new WarningRemovedEvent(warningId, accountId));
	}

	/** Phiên đăng nhập được giữ lại, nhưng từ request kế tiếp chỉ còn quyền như Khách (BR03). */
	@Override
	@Transactional
	public void block(long accountId, long adminId, String reason, @Nullable Long violationReportId) {
		if (lock(accountId).status() == AccountStatus.BLOCKED) {
			throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_BLOCKED", "Tổ chức đang bị chặn.");
		}
		Instant now = now();
		String blockReason = reason.strip();
		long blockId = sanctions.createBlock(accountId, adminId, blockReason, violationReportId, now);
		sanctions.changeStatus(accountId, AccountStatus.BLOCKED, now);
		events.publishEvent(new AccountBlockedEvent(blockId, accountId, blockReason));
	}

	@Transactional
	public void unblock(long accountId, long adminId) {
		lock(accountId);
		Instant now = now();
		long blockId = sanctions.closeBlock(accountId, adminId, now)
				.orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "NOT_BLOCKED",
						"Tổ chức không ở trạng thái bị chặn."));
		sanctions.changeStatus(accountId, statusByWarnings(accountId, now), now);
		events.publishEvent(new AccountUnblockedEvent(blockId, accountId));
	}

	/** Bắt buộc kèm cảnh cáo; các yêu cầu Apply/Interest đã gửi không đổi (BR36). */
	@Transactional
	public void revokeVerified(long accountId, long adminId, WarningNotice notice) {
		AccountState account = lock(accountId);
		if (!account.verified()) {
			throw new BusinessException(HttpStatus.CONFLICT, "NOT_VERIFIED", "Tổ chức không có tick xanh Verified.");
		}
		Instant now = now();
		long warningId = issueWarning(accountId, account, adminId, notice,
				new WarningCause(WarningReason.VERIFICATION_REVOKED, null), now);
		sanctions.revokeVerified(accountId, adminId, warningId, now);
	}

	@Transactional
	public void clearExpiredWarnings() {
		sanctions.clearExpiredWarnings(now());
	}

	private long issueWarning(long accountId, AccountState account, long adminId, WarningNotice notice,
			WarningCause cause, Instant now) {
		long warningId = sanctions.createWarning(accountId, adminId, notice.message(), cause, now,
				now.plus(Duration.ofDays(notice.durationDays())));
		if (account.status() != AccountStatus.BLOCKED) {
			sanctions.changeStatus(accountId, AccountStatus.WARNED, now);
		}
		events.publishEvent(new AccountWarnedEvent(warningId, accountId, cause.reason(), cause.referenceId(),
				notice.message()));
		return warningId;
	}

	private AccountStatus statusByWarnings(long accountId, Instant now) {
		return sanctions.hasActiveWarning(accountId, now) ? AccountStatus.WARNED : AccountStatus.NORMAL;
	}

	private AccountState lock(long accountId) {
		return sanctions.lock(accountId).orElseThrow(() -> new ResourceNotFoundException("tổ chức", accountId));
	}

	/** Cắt theo độ chính xác của PostgreSQL, để thời hạn đúng 7 ngày không bị làm tròn thành thiếu. */
	private static Instant now() {
		return Instant.now().truncatedTo(ChronoUnit.MICROS);
	}

}

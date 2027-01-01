package vosor.server.account.application.port;

import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;

import org.jspecify.annotations.Nullable;

import vosor.server.account.WarningCause;
import vosor.server.account.domain.WarningPeriod;
import vosor.server.common.AccountStatus;

/** Cảnh cáo, chặn, thu hồi Verified ({@code warnings}, {@code account_blocks}, {@code verification_revocations}). */
public interface SanctionRepository {

	/**
	 * Khóa tài khoản đã xác thực email tới hết giao dịch, để các biện pháp trên cùng một tổ chức chạy lần lượt.
	 *
	 * @return rỗng nếu không tồn tại hoặc chưa xác thực email
	 */
	Optional<AccountState> lock(long accountId);

	void changeStatus(long accountId, AccountStatus status, Instant now);

	/** Trả về id của cảnh cáo. */
	long createWarning(long accountId, long adminId, String message, WarningCause cause, Instant startedAt,
			Instant expiresAt);

	Optional<WarningPeriod> findWarning(long accountId, long warningId);

	void removeWarning(long warningId, long adminId, Instant now);

	boolean hasActiveWarning(long accountId, Instant now);

	/** Trả về id của lần chặn. */
	long createBlock(long accountId, long adminId, String reason, @Nullable Long violationReportId, Instant now);

	/** Ghi nhận bỏ chặn và trả về id của lần chặn đang mở; rỗng nếu không có. */
	OptionalLong closeBlock(long accountId, long adminId, Instant now);

	void revokeVerified(long accountId, long adminId, long warningId, Instant now);

	/**
	 * Đưa về {@code NORMAL} các tài khoản {@code WARNED} không còn cảnh cáo hiệu lực (BR34).
	 *
	 * @return số tài khoản đã đổi
	 */
	int clearExpiredWarnings(Instant now);

	record AccountState(AccountStatus status, boolean verified) {
	}

}

package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.account.WarningCause;
import vosor.server.account.WarningReason;
import vosor.server.account.application.port.SanctionRepository;
import vosor.server.account.domain.WarningPeriod;
import vosor.server.common.AccountStatus;

@Component
class JdbcSanctionRepository implements SanctionRepository {

	private static final String HAS_ACTIVE_WARNING = """
			exists (select 1 from warnings w where w.account_id = a.id and w.removed_at is null and w.expires_at > :now)
			""";

	private final JdbcClient jdbc;

	JdbcSanctionRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<AccountState> lock(long accountId) {
		return jdbc.sql("""
				select status, is_verified from accounts
				where id = ? and email_verified_at is not null for update
				""").param(accountId)
				.query((rs, rowNum) -> new AccountState(AccountStatus.valueOf(rs.getString("status")),
						rs.getBoolean("is_verified")))
				.optional();
	}

	@Override
	public void changeStatus(long accountId, AccountStatus status, Instant now) {
		jdbc.sql("update accounts set status = cast(? as account_status), updated_at = ? where id = ?")
				.params(status.name(), utc(now), accountId).update();
	}

	@Override
	public long createWarning(long accountId, long adminId, String message, WarningCause cause, Instant startedAt,
			Instant expiresAt) {
		return jdbc.sql("""
				insert into warnings (account_id, admin_id, message, started_at, expires_at, reason,
				                      violation_report_id, post_id, present_session_id)
				values (:accountId, :adminId, :message, :startedAt, :expiresAt, cast(:reason as warning_reason),
				        cast(:reportId as bigint), cast(:postId as bigint), cast(:presentSessionId as bigint))
				returning id
				""")
				.param("accountId", accountId).param("adminId", adminId).param("message", message)
				.param("startedAt", utc(startedAt)).param("expiresAt", utc(expiresAt))
				.param("reason", cause.reason().name())
				.param("reportId", reference(cause, WarningReason.VIOLATION_REPORT))
				.param("postId", reference(cause, WarningReason.POST_DELETED))
				.param("presentSessionId", reference(cause, WarningReason.PRESENT_VIOLATION))
				.query(Long.class).single();
	}

	@Override
	public Optional<WarningPeriod> findWarning(long accountId, long warningId) {
		return jdbc.sql("""
				select message, started_at, expires_at, removed_at from warnings where id = ? and account_id = ?
				""").params(warningId, accountId)
				.query((rs, rowNum) -> new WarningPeriod(rs.getString("message"),
						rs.getObject("started_at", OffsetDateTime.class).toInstant(),
						rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
						instantOrNull(rs.getObject("removed_at", OffsetDateTime.class))))
				.optional();
	}

	@Override
	public void removeWarning(long warningId, long adminId, Instant now) {
		jdbc.sql("update warnings set removed_at = ?, removed_by = ? where id = ?")
				.params(utc(now), adminId, warningId).update();
	}

	@Override
	public boolean hasActiveWarning(long accountId, Instant now) {
		return jdbc.sql("select " + HAS_ACTIVE_WARNING + " from accounts a where a.id = :id").param("id", accountId)
				.param("now", utc(now)).query(Boolean.class).single();
	}

	@Override
	public long createBlock(long accountId, long adminId, String reason, @Nullable Long violationReportId,
			Instant now) {
		return jdbc.sql("""
				insert into account_blocks (account_id, admin_id, reason, violation_report_id, blocked_at)
				values (:accountId, :adminId, :reason, cast(:reportId as bigint), :now) returning id
				""")
				.param("accountId", accountId).param("adminId", adminId).param("reason", reason)
				.param("reportId", violationReportId).param("now", utc(now)).query(Long.class).single();
	}

	@Override
	public OptionalLong closeBlock(long accountId, long adminId, Instant now) {
		return jdbc.sql("""
				update account_blocks set unblocked_at = ?, unblocked_by = ?
				where account_id = ? and unblocked_at is null returning id
				""").params(utc(now), adminId, accountId).query(Long.class).stream().mapToLong(Long::longValue).max();
	}

	@Override
	public void revokeVerified(long accountId, long adminId, long warningId, Instant now) {
		jdbc.sql("update accounts set is_verified = false, updated_at = ? where id = ?")
				.params(utc(now), accountId).update();
		jdbc.sql("""
				insert into verification_revocations (account_id, admin_id, warning_id, revoked_at) values (?, ?, ?, ?)
				""").params(accountId, adminId, warningId, utc(now)).update();
	}

	/**
	 * Khóa trước rồi kiểm tra lại bằng câu lệnh thứ hai: gộp một câu thì có thể bỏ sót cảnh cáo vừa được tạo bởi giao dịch
	 * mà câu lệnh đang chờ khóa.
	 */
	@Override
	public int clearExpiredWarnings(Instant now) {
		List<Long> ids = jdbc.sql("select a.id from accounts a where a.status = 'WARNED' and not "
				+ HAS_ACTIVE_WARNING + " for update of a skip locked").param("now", utc(now)).query(Long.class).list();
		if (ids.isEmpty()) {
			return 0;
		}
		return jdbc.sql("update accounts a set status = 'NORMAL', updated_at = :now "
				+ "where a.id in (:ids) and a.status = 'WARNED' and not " + HAS_ACTIVE_WARNING)
				.param("now", utc(now)).param("ids", ids).update();
	}

	private static @Nullable Long reference(WarningCause cause, WarningReason reason) {
		return cause.reason() == reason ? cause.referenceId() : null;
	}

	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}

	private static @Nullable Instant instantOrNull(@Nullable OffsetDateTime value) {
		return value != null ? value.toInstant() : null;
	}

}

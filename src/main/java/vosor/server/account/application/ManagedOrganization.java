package vosor.server.account.application;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

/** Tổ chức trong màn hình quản lý của Quản trị viên (UC37). */
public record ManagedOrganization(long accountId, UserRole type, String name, String email, AccountStatus status,
		boolean verified, Instant createdAt) {

	@Override
	public String toString() {
		return "ManagedOrganization[accountId=%d]".formatted(accountId);
	}

	public record AdminName(long id, String name) {
	}

	public record BlockEntry(long id, String reason, @Nullable Long violationReportId, AdminName blockedBy,
			Instant blockedAt, @Nullable Instant unblockedAt, @Nullable AdminName unblockedBy) {
	}

}

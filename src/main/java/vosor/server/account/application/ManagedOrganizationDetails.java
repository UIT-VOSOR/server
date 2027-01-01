package vosor.server.account.application;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.account.WarningCause;
import vosor.server.account.application.ManagedOrganization.AdminName;
import vosor.server.account.application.ManagedOrganization.BlockEntry;

/** Tổ chức kèm lịch sử cảnh cáo và chặn, mới nhất trước. */
public record ManagedOrganizationDetails(ManagedOrganization organization, List<ManagedWarning> warnings,
		List<BlockEntry> blocks) {

	/**
	 * @param active đang hiệu lực
	 * @param removable gỡ được: đang hiệu lực và đã qua 7 ngày (BR34)
	 */
	public record ManagedWarning(long id, String message, WarningCause cause, AdminName issuedBy, Instant startedAt,
			Instant expiresAt, @Nullable Instant removedAt, @Nullable AdminName removedBy, boolean active,
			boolean removable) {
	}

}

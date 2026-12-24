package vosor.server.account.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import vosor.server.account.WarningCause;
import vosor.server.account.application.ManagedOrganization;
import vosor.server.account.application.ManagedOrganization.AdminName;
import vosor.server.account.application.ManagedOrganization.BlockEntry;
import vosor.server.account.application.OrganizationCriteria;

/** Đọc tổ chức cho Quản trị viên; chỉ gồm tài khoản đã xác thực email. */
public interface ManagedOrganizationRepository {

	Page<ManagedOrganization> search(OrganizationCriteria criteria, Pageable pageable);

	Optional<ManagedOrganization> find(long accountId);

	/** Mọi cảnh cáo, mới nhất trước. */
	List<WarningData> findWarnings(long accountId);

	/** Mọi lần chặn, mới nhất trước. */
	List<BlockEntry> findBlocks(long accountId);

	record WarningData(long id, String message, WarningCause cause, AdminName issuedBy, Instant startedAt,
			Instant expiresAt, @Nullable Instant removedAt, @Nullable AdminName removedBy) {
	}

}

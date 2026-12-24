package vosor.server.account.adapter.in.web;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.WarningReason;
import vosor.server.account.application.ManagedOrganization.AdminName;
import vosor.server.account.application.ManagedOrganization.BlockEntry;
import vosor.server.account.application.ManagedOrganizationDetails;
import vosor.server.account.application.ManagedOrganizationDetails.ManagedWarning;

record ManagedOrganizationDetailsResponse(
		ManagedOrganizationResponse organization,
		@Schema(description = "Mọi cảnh cáo, mới nhất trước") List<ManagedWarningResponse> warnings,
		@Schema(description = "Mọi lần chặn, mới nhất trước") List<BlockResponse> blocks) {

	record ManagedWarningResponse(long id, String message, WarningReason reason,
			@Schema(description = "Id báo cáo, bài đăng hoặc phiên Present, tùy reason") @Nullable Long referenceId,
			AdminResponse issuedBy, Instant startedAt, Instant expiresAt, @Nullable Instant removedAt,
			@Nullable AdminResponse removedBy,
			@Schema(description = "Đang hiệu lực") boolean active,
			@Schema(description = "Gỡ được: đang hiệu lực và đã qua 7 ngày") boolean removable) {

		static ManagedWarningResponse of(ManagedWarning warning) {
			return new ManagedWarningResponse(warning.id(), warning.message(), warning.cause().reason(),
					warning.cause().referenceId(), AdminResponse.of(warning.issuedBy()), warning.startedAt(),
					warning.expiresAt(), warning.removedAt(), AdminResponse.ofNullable(warning.removedBy()),
					warning.active(), warning.removable());
		}

	}

	record BlockResponse(long id, String reason,
			@Schema(description = "Báo cáo vi phạm dẫn tới việc chặn") @Nullable Long violationReportId,
			AdminResponse blockedBy, Instant blockedAt, @Nullable Instant unblockedAt,
			@Nullable AdminResponse unblockedBy) {

		static BlockResponse of(BlockEntry block) {
			return new BlockResponse(block.id(), block.reason(), block.violationReportId(),
					AdminResponse.of(block.blockedBy()), block.blockedAt(), block.unblockedAt(),
					AdminResponse.ofNullable(block.unblockedBy()));
		}

	}

	@Schema(description = "Quản trị viên thực hiện")
	record AdminResponse(long id, String name) {

		static AdminResponse of(AdminName admin) {
			return new AdminResponse(admin.id(), admin.name());
		}

		static @Nullable AdminResponse ofNullable(@Nullable AdminName admin) {
			return admin != null ? of(admin) : null;
		}

	}

	static ManagedOrganizationDetailsResponse of(ManagedOrganizationDetails details) {
		return new ManagedOrganizationDetailsResponse(ManagedOrganizationResponse.of(details.organization()),
				details.warnings().stream().map(ManagedWarningResponse::of).toList(),
				details.blocks().stream().map(BlockResponse::of).toList());
	}

}

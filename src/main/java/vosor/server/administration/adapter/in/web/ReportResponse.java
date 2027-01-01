package vosor.server.administration.adapter.in.web;

import java.time.Instant;
import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.administration.ReportAction;
import vosor.server.administration.ReportStatus;
import vosor.server.administration.ReportTargetType;
import vosor.server.administration.application.ReportData;
import vosor.server.administration.application.ReportDetails;
import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

record ReportResponse(
		long id,
		ReportTargetType targetType,
		@Schema(description = "PORTFOLIO: id tài khoản tổ chức; POST: id bài đăng") long targetId,
		@Schema(description = "Tổ chức bị báo cáo, hoặc chủ của bài đăng bị báo cáo") PartyResponse reported,
		@Schema(description = "Caption của bài đăng, có thể chứa HTML; client phải lọc trước khi hiển thị")
		@Nullable String postCaption,
		@Schema(description = "Bài đăng bị báo cáo đã bị xóa") boolean targetDeleted,
		@Schema(description = "Tổ chức gửi báo cáo") PartyResponse reporter,
		String reason,
		ReportStatus status,
		Instant createdAt,
		@Schema(description = "Biện pháp đã áp dụng") Set<ReportAction> actions,
		@Schema(description = "Id Quản trị viên xử lý") @Nullable Long handledBy,
		@Nullable Instant handledAt,
		@Nullable String adminNote) {

	@Schema(name = "ReportPartyResponse")
	record PartyResponse(long accountId, @Schema(description = "VOLUNTEER hoặc SPONSOR") UserRole organizationType,
			String name, AccountStatus status) {

		static PartyResponse of(Organization organization) {
			return new PartyResponse(organization.accountId(), organization.role(), organization.name(),
					organization.status());
		}

	}

	static ReportResponse of(ReportDetails details) {
		ReportData report = details.report();
		return new ReportResponse(report.id(), report.targetType(), report.targetId(),
				PartyResponse.of(details.reported()), details.postCaption(), details.targetDeleted(),
				PartyResponse.of(details.reporter()), report.reason(), report.status(), report.createdAt(),
				details.actions(), report.handledBy(), report.handledAt(), report.adminNote());
	}

}

package vosor.server.portfolio.adapter.in.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ScaleLevel;
import vosor.server.portfolio.application.ProposalDetails;

@Schema(description = "Nội dung do tổ chức nhập, có thể chứa HTML; client phải lọc trước khi hiển thị")
record ProposalDetailsResponse(
		long id,
		@Schema(description = "Tài khoản sở hữu, dùng với GET /organizations/{accountId}") long ownerAccountId,
		String name,
		@Nullable String description,
		@Schema(description = "Id lĩnh vực, tra tên ở GET /fields") List<Long> fieldIds,
		@Nullable Integer participantCount,
		@Nullable ScaleLevel scaleLevel,
		@Nullable String location,
		LocalDate startDate,
		@Schema(description = "null nếu diễn ra trong một ngày") @Nullable LocalDate endDate,
		@Schema(description = "Ngân sách cần, VNĐ") @Nullable BigDecimal requiredBudget,
		@Nullable String offeredBenefits,
		List<CustomFieldResponse> customFields,
		@Schema(description = "Chỉ mục OPEN được đính kèm (BR21)") OpenStatus status,
		Instant createdAt,
		Instant updatedAt) {

	static ProposalDetailsResponse of(ProposalDetails proposal) {
		ProposalInfo info = proposal.data().info();
		return new ProposalDetailsResponse(info.id(), proposal.ownerAccountId(), info.name(), info.description(),
				info.fieldIds(), info.participantCount(), info.scaleLevel(), info.location(), info.startDate(),
				info.endDate(), info.requiredBudget(), info.offeredBenefits(),
				proposal.data().customFields().stream().map(CustomFieldResponse::of).toList(), info.status(),
				proposal.data().createdAt(), proposal.data().updatedAt());
	}

}

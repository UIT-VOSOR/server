package vosor.server.marketplace.adapter.in.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ScaleLevel;

@Schema(description = "Proposal theo thông tin hiện hành")
record ProposalResponse(
		long id,
		String name,
		@Nullable String description,
		@Nullable Integer participantCount,
		@Nullable ScaleLevel scaleLevel,
		@Nullable String location,
		LocalDate startDate,
		@Schema(description = "null nếu diễn ra trong một ngày") @Nullable LocalDate endDate,
		@Schema(description = "Ngân sách cần, VNĐ") @Nullable BigDecimal requiredBudget,
		@Nullable String offeredBenefits,
		@Schema(description = "CLOSED thì bài đăng không nhận Apply/Interest") OpenStatus status,
		@Schema(description = "Id lĩnh vực, tra tên ở GET /fields") List<Long> fieldIds) {

	static ProposalResponse of(ProposalInfo proposal) {
		return new ProposalResponse(proposal.id(), proposal.name(), proposal.description(),
				proposal.participantCount(), proposal.scaleLevel(), proposal.location(), proposal.startDate(),
				proposal.endDate(), proposal.requiredBudget(), proposal.offeredBenefits(), proposal.status(),
				proposal.fieldIds());
	}

}

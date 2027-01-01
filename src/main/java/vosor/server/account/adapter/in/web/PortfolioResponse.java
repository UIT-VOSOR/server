package vosor.server.account.adapter.in.web;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.application.OrganizationPortfolio;
import vosor.server.account.application.SponsorDetails;
import vosor.server.account.application.VolunteerDetails;
import vosor.server.account.application.port.PortfolioRepository.PortfolioData;
import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

record PortfolioResponse(
		long accountId,
		@Schema(description = "VOLUNTEER hoặc SPONSOR") UserRole organizationType,
		@Schema(description = "Tên tổ chức hoặc tên công ty") String name,
		@Schema(description = "URL tạm thời của logo, hạn 5 phút; không lưu lại") @Nullable URI logoUrl,
		@Schema(description = "Có tick xanh Verified") boolean verified,
		@Schema(description = "Trạng thái tài khoản (BR33)") AccountStatus status,
		@Nullable String contactPhone,
		@Nullable String contactEmail,
		@Schema(description = "Nội dung do tổ chức nhập, có thể chứa HTML; client phải lọc trước khi hiển thị")
		@Nullable String description,
		List<FieldResponse> fields,
		@Schema(description = "Chỉ có với Volunteer") @Nullable VolunteerDetails volunteer,
		@Schema(description = "Chỉ có với Sponsor") @Nullable SponsorDetails sponsor,
		@Schema(description = "Lịch sử cảnh cáo, mới nhất trước (BR35)") List<WarningResponse> warnings) {

	@Schema(description = "Một khoảng thời gian bị cảnh cáo")
	record WarningResponse(
			@Schema(description = "Lời cảnh cáo của Quản trị viên") String message,
			Instant startedAt,
			@Schema(description = "Thời điểm được gỡ, hoặc thời điểm hết hạn") Instant endsAt,
			@Schema(description = "Cảnh cáo đang hiệu lực") boolean active) {
	}

	static PortfolioResponse of(OrganizationPortfolio portfolio) {
		PortfolioData data = portfolio.data();
		return new PortfolioResponse(data.accountId(), data.organizationType(), data.name(), portfolio.logoUrl(),
				data.verified(), data.status(), data.contact().phone(), data.contact().email(),
				data.contact().description(), data.fields().stream().map(FieldResponse::of).toList(),
				data.volunteer(), data.sponsor(),
				portfolio.warnings().stream().map(warning -> new WarningResponse(warning.message(),
						warning.startedAt(), warning.endsAt(), warning.active())).toList());
	}

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "PortfolioResponse[accountId=%d]".formatted(accountId);
	}

}

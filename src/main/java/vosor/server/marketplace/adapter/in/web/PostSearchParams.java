package vosor.server.marketplace.adapter.in.web;

import java.math.BigDecimal;
import java.util.Set;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import vosor.server.marketplace.application.PostCriteria;
import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.ScaleLevel;

record PostSearchParams(
		@Parameter(description = "Tìm trong caption, tên và mô tả Proposal/Package; không phân biệt hoa thường và dấu")
		@Size(max = 200, message = "Từ khóa không được vượt quá {max} ký tự.") @Nullable String keyword,
		@Parameter(description = "Id lĩnh vực; có một trong các lĩnh vực là khớp") @Nullable Set<Long> fieldIds,
		@Parameter(description = "Cấp quy mô của Proposal") @Nullable Set<ScaleLevel> scaleLevels,
		@Parameter(description = "Số lượng tham gia tối thiểu") @Nullable Integer minParticipants,
		@Parameter(description = "Số lượng tham gia tối đa") @Nullable Integer maxParticipants,
		@Parameter(description = "Ngân sách cần tối thiểu của Proposal, VNĐ") @Nullable BigDecimal minBudget,
		@Parameter(description = "Ngân sách cần tối đa của Proposal, VNĐ") @Nullable BigDecimal maxBudget,
		@Parameter(description = "Số tiền tối thiểu của Package hiện kim, VNĐ") @Nullable BigDecimal minCashAmount,
		@Parameter(description = "Số tiền tối đa của Package hiện kim, VNĐ") @Nullable BigDecimal maxCashAmount,
		@Parameter(description = "Có ít nhất một Package thuộc loại này") @Nullable PackageType packageType) {

	PostCriteria toCriteria() {
		return new PostCriteria(keyword, fieldIds != null ? fieldIds : Set.of(),
				scaleLevels != null ? scaleLevels : Set.of(), minParticipants, maxParticipants, minBudget, maxBudget,
				minCashAmount, maxCashAmount, packageType);
	}

}

package vosor.server.portfolio.adapter.in.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.ScaleLevel;
import vosor.server.portfolio.application.ProposalContent;

/** Toàn bộ nội dung Proposal; khi sửa, trường tùy chọn để trống là xóa giá trị cũ. */
record ProposalRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG) String name,
		@Nullable String description,
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Schema(description = "Id các lĩnh vực chọn từ danh mục, ít nhất một") Set<@NotNull Long> fieldIds,
		@Positive(message = ValidationMessages.NOT_POSITIVE) @Nullable Integer participantCount,
		@Nullable ScaleLevel scaleLevel,
		@Size(max = 500, message = ValidationMessages.TOO_LONG) @Nullable String location,
		@NotNull(message = ValidationMessages.REQUIRED) LocalDate startDate,
		@Schema(description = "Để trống nếu diễn ra trong một ngày") @Nullable LocalDate endDate,
		@Positive(message = ValidationMessages.NOT_POSITIVE)
		@Digits(integer = ValidationMessages.MONEY_DIGITS, fraction = 0, message = ValidationMessages.NOT_WHOLE_VND)
		@Schema(description = "Ngân sách cần, VNĐ") @Nullable BigDecimal requiredBudget,
		@Schema(description = "Quyền lợi có thể cung cấp") @Nullable String offeredBenefits,
		@Size(max = ValidationMessages.MAX_ROWS, message = ValidationMessages.TOO_MANY)
		@Schema(description = "Trường tùy biến theo thứ tự hiển thị; khi sửa thì thay toàn bộ")
		@Nullable List<@NotNull @Valid CustomFieldRequest> customFields) {

	ProposalContent toContent() {
		return new ProposalContent(name, description, fieldIds, participantCount, scaleLevel, location, startDate,
				endDate, requiredBudget, offeredBenefits, CustomFieldRequest.toCustomFields(customFields));
	}

}

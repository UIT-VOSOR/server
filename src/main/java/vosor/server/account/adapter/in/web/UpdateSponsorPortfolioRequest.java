package vosor.server.account.adapter.in.web;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Thay toàn bộ thông tin; trường tùy chọn để trống là xóa giá trị cũ. */
record UpdateSponsorPortfolioRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG) String name,
		@Size(max = 20, message = ValidationMessages.TOO_LONG) @Nullable String contactPhone,
		@Size(max = 255, message = ValidationMessages.TOO_LONG)
		@Email(regexp = "|" + ValidationMessages.EMAIL_PATTERN, message = ValidationMessages.INVALID_EMAIL)
		@Nullable String contactEmail,
		@Nullable String description,
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Schema(description = "Id các lĩnh vực chọn từ danh mục, ít nhất một")
		Set<@NotNull Long> fieldIds,
		@Size(max = 20, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Mã số thuế, không trùng với Sponsor khác") @Nullable String taxCode,
		@Size(max = 500, message = ValidationMessages.TOO_LONG) @Nullable String address) {
}

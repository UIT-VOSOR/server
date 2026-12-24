package vosor.server.account.adapter.in.web;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** Thay toàn bộ thông tin; trường tùy chọn để trống là xóa giá trị cũ. */
record UpdateVolunteerPortfolioRequest(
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
		@Min(value = 1, message = "Năm thành lập không hợp lệ.")
		@Max(value = 9999, message = "Năm thành lập không hợp lệ.") @Nullable Integer foundedYear,
		@Size(max = 255, message = ValidationMessages.TOO_LONG) @Nullable String university,
		@Size(max = 255, message = ValidationMessages.TOO_LONG) @Nullable String faculty) {
}

package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record RegisterRequest(
		@NotNull(message = ValidationMessages.REQUIRED) OrganizationType accountType,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Tên tổ chức (Volunteer) hoặc tên công ty (Sponsor)", example = "CLB Tình nguyện")
		String organizationName,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG)
		@Email(regexp = ValidationMessages.EMAIL_PATTERN, message = ValidationMessages.INVALID_EMAIL)
		@Schema(example = "clb@example.com") String email,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "Ít nhất 8 ký tự, gồm cả chữ và số") String password) {

	/** Loại tổ chức chọn khi đăng ký. */
	enum OrganizationType {
		VOLUNTEER, SPONSOR
	}

	/** Không để mật khẩu lọt vào log. */
	@Override
	public String toString() {
		return "RegisterRequest[accountType=%s]".formatted(accountType);
	}

}

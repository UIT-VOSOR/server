package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record ResetPasswordRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "Giá trị token trong link của email") String token,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "Ít nhất 8 ký tự, gồm cả chữ và số") String newPassword) {

	/** Không để token và mật khẩu lọt vào log. */
	@Override
	public String toString() {
		return "ResetPasswordRequest[]";
	}

}

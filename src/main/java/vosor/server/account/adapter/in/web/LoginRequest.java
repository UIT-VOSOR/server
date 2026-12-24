package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record LoginRequest(
		@NotBlank(message = LoginRequest.REQUIRED) @Size(max = 255) @Schema(example = "clb@example.com") String email,
		@NotBlank(message = LoginRequest.REQUIRED) String password) {

	/** MSG 1. */
	static final String REQUIRED = "Vui lòng nhập đầy đủ các trường bắt buộc.";

	/** Không để mật khẩu lọt vào log. */
	@Override
	public String toString() {
		return "LoginRequest[email=%s]".formatted(email);
	}

}

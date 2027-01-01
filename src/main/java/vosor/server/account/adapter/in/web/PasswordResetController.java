package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.PasswordResetService;
import vosor.server.common.ApiPaths;

@RestController
@RequestMapping(ApiPaths.V1 + "/auth")
@Tag(name = "Quên mật khẩu", description = "Đặt lại mật khẩu của tổ chức qua link gửi tới email")
class PasswordResetController {

	private final PasswordResetService passwordReset;

	PasswordResetController(PasswordResetService passwordReset) {
		this.passwordReset = passwordReset;
	}

	@PostMapping("/forgot-password")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@SecurityRequirements
	@Operation(summary = "Yêu cầu link đặt lại mật khẩu", description = """
			Gửi link hiệu lực 30 phút tới email (UC03). Mã lỗi: VALIDATION_FAILED (400), EMAIL_NOT_REGISTERED (404), \
			RATE_LIMITED (429, quá 3 lần mỗi giờ cho một email).""")
	void requestLink(@Valid @RequestBody ForgotPasswordRequest request) {
		passwordReset.requestLink(request.email());
	}

	@PostMapping("/reset-password/check")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@SecurityRequirements
	@Operation(summary = "Kiểm tra link đặt lại mật khẩu", description = """
			Gọi khi người dùng vừa mở link, trước khi hiển thị ô nhập mật khẩu mới; không làm mất hiệu lực link. \
			Mã lỗi: INVALID_RESET_LINK (400).""")
	void checkLink(@Valid @RequestBody LinkTokenRequest request) {
		passwordReset.checkLink(request.token());
	}

	@PostMapping("/reset-password")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@SecurityRequirements
	@Operation(summary = "Đặt lại mật khẩu", description = """
			Đổi mật khẩu bằng token trong link (dùng một lần) và đăng xuất khỏi mọi thiết bị. Mã lỗi: \
			INVALID_PASSWORD, INVALID_RESET_LINK (400).""")
	void reset(@Valid @RequestBody ResetPasswordRequest request) {
		passwordReset.reset(request.token(), request.newPassword());
	}

}

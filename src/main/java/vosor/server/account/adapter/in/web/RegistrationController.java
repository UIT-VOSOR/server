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

import vosor.server.account.application.RegistrationService;
import vosor.server.common.ApiPaths;

@RestController
@RequestMapping(ApiPaths.V1 + "/auth")
@Tag(name = "Đăng ký", description = "Đăng ký tài khoản tổ chức và xác thực email")
class RegistrationController {

	private final RegistrationService registration;

	RegistrationController(RegistrationService registration) {
		this.registration = registration;
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	@SecurityRequirements
	@Operation(summary = "Đăng ký tài khoản tổ chức", description = """
			Tạo tài khoản kèm portfolio (UC01) và gửi link xác thực hiệu lực 15 phút tới email. Không tự đăng nhập. \
			Không xác thực trước khi link hết hạn thì tài khoản bị xóa và email đăng ký lại được. Mã lỗi: \
			VALIDATION_FAILED, INVALID_PASSWORD (400), EMAIL_TAKEN (409).""")
	void register(@Valid @RequestBody RegisterRequest request) {
		switch (request.accountType()) {
			case VOLUNTEER -> registration.registerVolunteer(request.email(), request.password(),
					request.organizationName());
			case SPONSOR -> registration.registerSponsor(request.email(), request.password(),
					request.organizationName());
		}
	}

	@PostMapping("/verify-email")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@SecurityRequirements
	@Operation(summary = "Xác thực email đăng ký", description = """
			Dùng token trong link của email, chỉ dùng được một lần. Mã lỗi: INVALID_VERIFICATION_LINK (400).""")
	void verifyEmail(@Valid @RequestBody LinkTokenRequest request) {
		registration.verifyEmail(request.token());
	}

	@PostMapping("/resend-verification")
	@ResponseStatus(HttpStatus.ACCEPTED)
	@SecurityRequirements
	@Operation(summary = "Gửi lại link xác thực email", description = """
			Dùng ở màn hình sau đăng ký, hoặc khi đăng nhập gặp EMAIL_NOT_VERIFIED (UC01-BR9). Link mới hiệu lực 15 phút \
			và vô hiệu link cũ. Mã lỗi: VALIDATION_FAILED (400), EMAIL_NOT_REGISTERED (404), EMAIL_ALREADY_VERIFIED \
			(409), RATE_LIMITED (429, cách lần gửi trước chưa đủ 60 giây hoặc quá 3 lần mỗi giờ; số giây cần chờ ở \
			header Retry-After).""")
	void resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
		registration.resendVerificationLink(request.email());
	}

}

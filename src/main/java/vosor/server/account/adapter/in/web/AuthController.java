package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.IssuedSession;
import vosor.server.account.application.LoginService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.SessionCookies;
import vosor.server.common.SessionRealm;

@RestController
@RequestMapping(ApiPaths.V1 + "/auth")
@Tag(name = "Xác thực", description = "Phiên đăng nhập của tổ chức (Volunteer, Sponsor)")
class AuthController {

	private final LoginService loginService;

	private final LogoutHandler logoutHandler;

	private final SessionCookies cookies;

	AuthController(LoginService loginService, LogoutHandler logoutHandler, SessionCookies cookies) {
		this.loginService = loginService;
		this.logoutHandler = logoutHandler;
		this.cookies = cookies;
	}

	@PostMapping("/login")
	@SecurityRequirements
	@Operation(summary = "Đăng nhập tổ chức", description = """
			Tạo phiên 7 ngày (UC02). Web nhận token qua cookie HttpOnly, Mobile app gọi với client=MOBILE để nhận token \
			trong body. Mã lỗi: INVALID_CREDENTIALS (401), EMAIL_NOT_VERIFIED (403), LOGIN_LOCKED (429, sai mật khẩu \
			5 lần trong 15 phút). Tài khoản bị chặn vẫn đăng nhập được, trả về status = BLOCKED.""")
	ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
			@Parameter(description = "Cách nhận token phiên") @RequestParam(defaultValue = "WEB") ClientType client) {
		IssuedSession session = loginService.loginOrganization(request.email(), request.password());
		if (client == ClientType.MOBILE) {
			return ResponseEntity.ok(LoginResponse.withToken(session));
		}
		return ResponseEntity.ok()
				.header(HttpHeaders.SET_COOKIE,
						cookies.issue(SessionRealm.ORGANIZATION, session.token(), session.timeToLive()).toString())
				.body(LoginResponse.withoutToken(session));
	}

	@PostMapping("/logout")
	@Operation(summary = "Đăng xuất tổ chức",
			description = "Xóa phiên hiện tại và cookie phiên. Phiên đã hết hạn vẫn trả về 204.")
	ResponseEntity<Void> logout(@AuthenticationPrincipal @Nullable AuthenticatedUser user) {
		return logoutHandler.logout(user, SessionRealm.ORGANIZATION);
	}

	@GetMapping("/me")
	@Operation(summary = "Người dùng hiện tại",
			description = "Vai trò và trạng thái tài khoản hiện hành; tài khoản bị chặn vẫn gọi được.")
	CurrentUserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
		return CurrentUserResponse.of(user);
	}

}

package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.IssuedSession;
import vosor.server.account.application.LoginService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.SessionCookies;
import vosor.server.common.SessionRealm;

@RestController
@RequestMapping(ApiPaths.ADMIN_V1 + "/auth")
@Tag(name = "Xác thực Quản trị viên", description = "Phiên đăng nhập của Quản trị viên, tách biệt với tổ chức")
class AdminAuthController {

	private final LoginService loginService;

	private final LogoutHandler logoutHandler;

	private final SessionCookies cookies;

	AdminAuthController(LoginService loginService, LogoutHandler logoutHandler, SessionCookies cookies) {
		this.loginService = loginService;
		this.logoutHandler = logoutHandler;
		this.cookies = cookies;
	}

	@PostMapping("/login")
	@SecurityRequirements
	@Operation(summary = "Đăng nhập Quản trị viên", description = """
			Tạo phiên 7 ngày, token nằm trong cookie HttpOnly riêng của Web admin. Mã lỗi: INVALID_CREDENTIALS (401), \
			LOGIN_LOCKED (429, sai mật khẩu 5 lần trong 15 phút).""")
	ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
		IssuedSession session = loginService.loginAdmin(request.email(), request.password());
		return ResponseEntity.ok()
				.header(HttpHeaders.SET_COOKIE,
						cookies.issue(SessionRealm.ADMIN, session.token(), session.timeToLive()).toString())
				.body(LoginResponse.withoutToken(session));
	}

	@PostMapping("/logout")
	@Operation(summary = "Đăng xuất Quản trị viên",
			description = "Xóa phiên hiện tại và cookie phiên. Phiên đã hết hạn vẫn trả về 204.")
	ResponseEntity<Void> logout(@AuthenticationPrincipal @Nullable AuthenticatedUser user) {
		return logoutHandler.logout(user, SessionRealm.ADMIN);
	}

	@GetMapping("/me")
	@Operation(summary = "Quản trị viên hiện tại")
	CurrentUserResponse me(@AuthenticationPrincipal AuthenticatedUser user) {
		return CurrentUserResponse.of(user);
	}

}

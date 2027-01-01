package vosor.server.account.adapter.in.web;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import vosor.server.account.application.SessionService;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.SessionCookies;
import vosor.server.common.SessionRealm;

/** Đăng xuất dùng chung cho hai vùng: xóa phiên nếu còn, và luôn xóa cookie. */
@Component
class LogoutHandler {

	private final SessionService sessions;

	private final SessionCookies cookies;

	LogoutHandler(SessionService sessions, SessionCookies cookies) {
		this.sessions = sessions;
		this.cookies = cookies;
	}

	ResponseEntity<Void> logout(@Nullable AuthenticatedUser user, SessionRealm realm) {
		if (user != null) {
			sessions.close(user.sessionId());
		}
		return ResponseEntity.noContent()
				.header(HttpHeaders.SET_COOKIE, cookies.clear(realm).toString())
				.build();
	}

}

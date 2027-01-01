package vosor.server.common.web;

import java.time.Duration;
import java.util.Optional;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.WebUtils;

import vosor.server.common.SessionCookies;
import vosor.server.common.SessionRealm;

@Component
class DefaultSessionCookies implements SessionCookies {

	static final String ORGANIZATION_COOKIE = "vosor_session";

	static final String ADMIN_COOKIE = "vosor_admin_session";

	private final SessionCookieProperties properties;

	DefaultSessionCookies(SessionCookieProperties properties) {
		this.properties = properties;
	}

	@Override
	public ResponseCookie issue(SessionRealm realm, String token, Duration maxAge) {
		return ResponseCookie.from(name(realm), token)
				.httpOnly(true)
				.secure(properties.secure())
				// Lax thay vì Strict: mở Web từ link trong email vẫn giữ đăng nhập. Web và API cùng site nên lời gọi
				// fetch từ Web tới API vẫn kèm cookie.
				.sameSite("Lax")
				.domain(StringUtils.hasText(properties.domain()) ? properties.domain() : null)
				.path("/")
				.maxAge(maxAge)
				.build();
	}

	@Override
	public ResponseCookie clear(SessionRealm realm) {
		return issue(realm, "", Duration.ZERO);
	}

	@Override
	public Optional<String> read(HttpServletRequest request, SessionRealm realm) {
		return Optional.ofNullable(WebUtils.getCookie(request, name(realm)))
				.map(Cookie::getValue)
				.filter(StringUtils::hasText);
	}

	static String name(SessionRealm realm) {
		return realm == SessionRealm.ADMIN ? ADMIN_COOKIE : ORGANIZATION_COOKIE;
	}

}

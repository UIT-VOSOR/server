package vosor.server.common;

import java.time.Duration;
import java.util.Optional;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;

/** Cookie phiên của Web (HttpOnly, Secure, SameSite). Mỗi {@link SessionRealm} có tên cookie riêng. */
public interface SessionCookies {

	/** Cookie mang token phiên, gửi kèm response đăng nhập. */
	ResponseCookie issue(SessionRealm realm, String token, Duration maxAge);

	/** Cookie rỗng, hết hạn ngay, để trình duyệt xóa cookie phiên. */
	ResponseCookie clear(SessionRealm realm);

	/** Token trong cookie của vùng đăng nhập, nếu có. */
	Optional<String> read(HttpServletRequest request, SessionRealm realm);

}

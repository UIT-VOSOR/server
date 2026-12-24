package vosor.server.common.web;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.SessionAuthenticator;
import vosor.server.common.SessionCookies;
import vosor.server.common.SessionRealm;

/**
 * Xác thực request bằng token phiên: header {@code Authorization: Bearer} (Mobile app, AI Service, Server Component)
 * hoặc cookie (Web). API quản trị và actuator chỉ đọc cookie Quản trị viên, API khác chỉ đọc cookie tổ chức.
 *
 * <p>Token không hợp lệ được bỏ qua: request tiếp tục với quyền Khách. Tài khoản bị chặn vẫn có principal (để đăng
 * xuất, xem trạng thái) nhưng không có vai trò nào (BR03, BR15).
 *
 * <p>Không khai báo là bean, để servlet container không tự đăng ký filter này ngoài chuỗi của Spring Security.
 */
class SessionAuthenticationFilter extends OncePerRequestFilter {

	private static final String BEARER_PREFIX = "Bearer ";

	private final SessionAuthenticator authenticator;

	private final SessionCookies cookies;

	SessionAuthenticationFilter(SessionAuthenticator authenticator, SessionCookies cookies) {
		this.authenticator = authenticator;
		this.cookies = cookies;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		token(request).flatMap(authenticator::authenticate).ifPresent(user -> {
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, authorities(user)));
			SecurityContextHolder.setContext(context);
		});
		chain.doFilter(request, response);
	}

	private Optional<String> token(HttpServletRequest request) {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
			return Optional.of(header.substring(BEARER_PREFIX.length()).trim());
		}
		return cookies.read(request, realm(request));
	}

	private static SessionRealm realm(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		return path.startsWith(ApiPaths.ADMIN_V1 + "/") || path.startsWith("/actuator/")
				? SessionRealm.ADMIN : SessionRealm.ORGANIZATION;
	}

	private static List<GrantedAuthority> authorities(AuthenticatedUser user) {
		return user.isBlocked() ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name()));
	}

}

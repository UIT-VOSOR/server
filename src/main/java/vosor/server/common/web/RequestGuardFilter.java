package vosor.server.common.web;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.RateLimit;
import vosor.server.common.RateLimitExceededException;
import vosor.server.common.RateLimiter;

/**
 * Chạy ngay sau {@link SessionAuthenticationFilter}:
 * <ul>
 * <li>Gắn {@value #CLIENT_IP} và {@value #USER} (ví dụ {@code SPONSOR:12}) vào mọi dòng log của request.</li>
 * <li>Giới hạn tần suất theo IP cho đăng nhập và cho request chưa đăng nhập.</li>
 * </ul>
 *
 * <p>Không khai báo là bean, để servlet container không tự đăng ký filter này ngoài chuỗi của Spring Security.
 */
class RequestGuardFilter extends OncePerRequestFilter {

	static final String CLIENT_IP = "client_ip";

	static final String USER = "user";

	private final ClientIpResolver clientIps;

	private final RateLimiter rateLimiter;

	private final HandlerExceptionResolver exceptionResolver;

	RequestGuardFilter(ClientIpResolver clientIps, RateLimiter rateLimiter,
			HandlerExceptionResolver exceptionResolver) {
		this.clientIps = clientIps;
		this.rateLimiter = rateLimiter;
		this.exceptionResolver = exceptionResolver;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String ip = clientIps.resolve(request);
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		MDC.put(CLIENT_IP, ip);
		if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
			MDC.put(USER, user.role() + ":" + user.id());
		}
		try {
			RateLimit limit = limitFor(request, authentication != null);
			if (limit != null) {
				rateLimiter.acquire(limit, ip);
			}
			chain.doFilter(request, response);
		}
		catch (RateLimitExceededException ex) {
			exceptionResolver.resolveException(request, response, null, ex);
		}
		finally {
			MDC.remove(CLIENT_IP);
			MDC.remove(USER);
		}
	}

	private static @Nullable RateLimit limitFor(HttpServletRequest request, boolean authenticated) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		if ("POST".equals(request.getMethod())
				&& (path.equals(ApiPaths.V1 + "/auth/login") || path.equals(ApiPaths.ADMIN_V1 + "/auth/login"))) {
			return RateLimit.LOGIN;
		}
		return !authenticated && path.startsWith("/api/") ? RateLimit.GUEST_API : null;
	}

}

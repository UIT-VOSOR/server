package vosor.server.common.web;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import vosor.server.common.BusinessException;

/**
 * Chặn request gọi thẳng địa chỉ công khai của Railway để tránh Cloudflare (C-TEC-10): chỉ nhận request có khóa do
 * Cloudflare gắn, hoặc khóa của server Next.js gọi qua mạng riêng. Health check của Railway không có khóa nên được miễn.
 *
 * <p>Không khai báo là bean, để servlet container không tự đăng ký filter này ngoài chuỗi của Spring Security.
 */
class OriginGuardFilter extends OncePerRequestFilter {

	private static final String HEALTH = "/actuator/health";

	private final ClientIpResolver clientIps;

	private final HandlerExceptionResolver exceptionResolver;

	OriginGuardFilter(ClientIpResolver clientIps, HandlerExceptionResolver exceptionResolver) {
		this.clientIps = clientIps;
		this.exceptionResolver = exceptionResolver;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (isHealthCheck(request) || clientIps.isTrustedOrigin(request)) {
			chain.doFilter(request, response);
			return;
		}
		exceptionResolver.resolveException(request, response, null, new BusinessException(HttpStatus.FORBIDDEN,
				ApiErrorCodes.ORIGIN_NOT_ALLOWED, "Yêu cầu không đi qua địa chỉ chính thức của VOSOR."));
	}

	private static boolean isHealthCheck(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		return path.equals(HEALTH) || path.startsWith(HEALTH + "/");
	}

}

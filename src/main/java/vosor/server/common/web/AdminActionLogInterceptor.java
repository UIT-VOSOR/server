package vosor.server.common.web;

import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import vosor.server.common.AuthenticatedUser;

/**
 * Ghi log mọi request ghi của API quản trị (ASR-19), kể cả request thất bại, nên thao tác mới không cần tự ghi log.
 *
 * <p>Log chỉ để tra cứu trong 30 ngày. Quản trị viên, biện pháp, lý do và thời điểm vẫn phải lưu trên bản ghi nghiệp vụ
 * của từng thao tác. Không ghi nội dung body và query, vì có thể chứa dữ liệu nhạy cảm.
 */
class AdminActionLogInterceptor implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(AdminActionLogInterceptor.class);

	private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

	@Override
	public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
			@Nullable Exception ex) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (READ_METHODS.contains(request.getMethod()) || authentication == null
				|| !(authentication.getPrincipal() instanceof AuthenticatedUser admin)) {
			return;
		}
		String action = request.getMethod() + " " + request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
		log.atInfo()
				.addKeyValue("event", "admin_action")
				.addKeyValue("admin_id", admin.id())
				.addKeyValue("action", action)
				.addKeyValue("path", request.getRequestURI())
				.addKeyValue("status", response.getStatus())
				.log("Quản trị viên {} thực hiện {}: {}", admin.id(), action, response.getStatus());
	}

}

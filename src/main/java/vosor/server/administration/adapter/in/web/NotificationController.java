package vosor.server.administration.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.administration.application.NotificationService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;

/**
 * Mở cho cả tổ chức đang bị chặn (quyết định D-17). Tài khoản này không có vai trò nào, nên điều kiện là "không phải
 * Quản trị viên" thay vì liệt kê vai trò; id của Quản trị viên có thể trùng id tổ chức.
 */
@RestController
@RequestMapping(ApiPaths.V1 + "/me/notifications")
@PreAuthorize("isAuthenticated() and !hasRole('ADMIN')")
@Tag(name = "Thông báo", description = "Tổ chức xem thông báo của mình (UC36), kể cả khi đang bị chặn")
class NotificationController {

	private final NotificationService notifications;

	NotificationController(NotificationService notifications) {
		this.notifications = notifications;
	}

	@GetMapping
	@Operation(summary = "Danh sách thông báo", description = """
			Mới nhất trước, gồm cả thông báo đã đọc. Mở đối tượng liên quan theo refType, refId; đối tượng có thể đã bị \
			xóa hoặc không còn xem được. Thông báo mới được đẩy với cùng cấu trúc qua STOMP tới đích \
			/user/queue/notifications; khi kết nối lại, client gọi API này để lấy phần bị lỡ. Mã lỗi: INVALID_CURSOR (400).""")
	CursorPage<NotificationResponse> list(@AuthenticationPrincipal AuthenticatedUser user, CursorPageRequest page) {
		return notifications.list(user.id(), page).map(NotificationResponse::of);
	}

	@GetMapping("/unread-count")
	@Operation(summary = "Số thông báo chưa đọc", description = "Hiển thị trên biểu tượng Thông báo.")
	UnreadCountResponse unreadCount(@AuthenticationPrincipal AuthenticatedUser user) {
		return new UnreadCountResponse(notifications.countUnread(user.id()));
	}

	@PostMapping("/{notificationId}/read")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Đánh dấu đã đọc", description = """
			Gọi khi người dùng mở thông báo; gọi lại với thông báo đã đọc không báo lỗi. Mã lỗi: NOT_FOUND (404).""")
	void markRead(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long notificationId) {
		notifications.markRead(user.id(), notificationId);
	}

}

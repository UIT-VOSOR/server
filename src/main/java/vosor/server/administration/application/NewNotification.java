package vosor.server.administration.application;

import org.jspecify.annotations.Nullable;

/**
 * Thông báo cần tạo.
 *
 * @param accountId tổ chức nhận
 * @param eventKey định danh sự kiện, dạng {@code <loại sự kiện>:<id>}; mỗi lần sự kiện thật sự xảy ra phải có khóa riêng,
 * còn khi phát lại thì khóa giữ nguyên
 */
public record NewNotification(long accountId, String eventKey, NotificationType type, String title,
		@Nullable String content, NotificationRef ref) {
}

package vosor.server.administration.application;

/**
 * Đối tượng mà thông báo dẫn tới (UC36-BR3, quyết định D-19). Đối tượng có thể đã bị xóa hoặc không còn xem được khi
 * người dùng mở thông báo.
 */
public record NotificationRef(Type type, long id) {

	/** Lưu ở {@code notifications.ref_type} bằng chữ thường. */
	public enum Type {

		/** Portfolio của tổ chức, theo id tài khoản. */
		ACCOUNT,

		POST,

		CONNECTION_REQUEST,

		NEGOTIATE,

		/** Kênh chat Standard. */
		CONVERSATION,

		VERIFICATION_REQUEST

	}

}

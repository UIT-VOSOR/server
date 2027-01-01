package vosor.server.account.adapter.in.web;

/** Cách client nhận token phiên. */
enum ClientType {

	/** Token nằm trong cookie HttpOnly, không có trong body để JavaScript không đọc được. */
	WEB,

	/** Token nằm trong body, ứng dụng lưu vào secure storage và gửi lại bằng {@code Authorization: Bearer}. */
	MOBILE

}

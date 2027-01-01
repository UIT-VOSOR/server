package vosor.server.common;

/** Vai trò của người dùng đã đăng nhập; dùng trong {@code @PreAuthorize("hasRole('VOLUNTEER')")}. */
public enum UserRole {

	/** Tổ chức tình nguyện, BTC chương trình sinh viên. */
	VOLUNTEER,

	/** Nhà tài trợ. */
	SPONSOR,

	/** Quản trị viên (bảng {@code admins}, tách biệt với tài khoản tổ chức – C-SCO-03). */
	ADMIN

}

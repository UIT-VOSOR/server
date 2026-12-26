package vosor.server.negotiate;

/** Lý do Negotiate bị Cancel, khớp enum {@code cancel_source} trong CSDL. */
public enum CancelSource {

	/** Hai bên cùng chọn Hủy (UC42). */
	BOTH_PARTIES,

	ADMIN,

	/** Một bên bị chặn (BR03). */
	ACCOUNT_BLOCKED

}

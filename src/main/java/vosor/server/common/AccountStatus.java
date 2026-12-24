package vosor.server.common;

/** Trạng thái tài khoản tổ chức (BR33). */
public enum AccountStatus {

	NORMAL,

	/** Bị cảnh cáo: không giới hạn tính năng. */
	WARNED,

	/** Bị chặn: chỉ còn quyền như Khách (BR03, BR15). */
	BLOCKED

}

package vosor.server.account;

/** Trạng thái yêu cầu xác minh (UC05, UC39). Chỉ {@code PENDING} chuyển được sang hai trạng thái còn lại. */
public enum VerificationStatus {
	/** Chờ duyệt. */
	PENDING,
	/** Chấp nhận, tổ chức được gắn tick xanh. */
	ACCEPTED,
	/** Từ chối kèm lý do. */
	DENIED
}

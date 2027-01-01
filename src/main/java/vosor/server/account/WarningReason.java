package vosor.server.account;

/** Nguồn gốc của cảnh cáo ({@code warnings.reason}). */
public enum WarningReason {

	/** Quản trị viên cảnh cáo trực tiếp (UC37). */
	MANUAL,

	/** Xử lý báo cáo vi phạm (UC44). */
	VIOLATION_REPORT,

	/** Kèm theo việc xóa bài đăng vi phạm (UC38). */
	POST_DELETED,

	/** Kèm theo việc dừng hoặc xóa phiên Present vi phạm (UC38, Phase 3). */
	PRESENT_VIOLATION,

	/** Kèm theo việc thu hồi Verified (UC63). */
	VERIFICATION_REVOKED

}

package vosor.server.administration;

/** Trạng thái báo cáo vi phạm. Chỉ {@code PENDING} chuyển được sang hai trạng thái còn lại. */
public enum ReportStatus {

	/** Chờ xử lý. */
	PENDING,

	/** Đã xử lý, kèm ít nhất một biện pháp. */
	RESOLVED,

	/** Bỏ qua. */
	DISMISSED

}

package vosor.server.administration;

/** Biện pháp áp dụng khi xử lý báo cáo ({@code report_actions.action}); các biện pháp khác thêm ở Phase 2, 3. */
public enum ReportAction {

	/** Cảnh cáo tổ chức, hoặc chủ của nội dung bị báo cáo. */
	WARN,

	/** Chặn tổ chức. */
	BLOCK,

	/** Xóa bài đăng. */
	DELETE_POST

}

package vosor.server.administration;

/** Loại đối tượng bị báo cáo (BR02). Negotiate thêm ở Phase 2; phiên Present và Post-report ở Phase 3. */
public enum ReportTargetType {

	/** Portfolio của tổ chức; id là id tài khoản. */
	PORTFOLIO,

	/** Bài đăng. */
	POST

}

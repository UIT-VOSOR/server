package vosor.server.administration;

/** Báo cáo vi phạm vừa được xử lý hoặc bỏ qua (UC44); dùng để tạo thông báo {@code REPORT_RESULT} cho bên gửi. */
public record ReportHandledEvent(long reportId, long reporterAccountId, ReportStatus status) {
}

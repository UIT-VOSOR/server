package vosor.server.postreport;

/**
 * Quản trị viên xóa phần Post-report vi phạm khi xử lý báo cáo (UC44-BR7). Gọi trong giao dịch xử lý báo cáo.
 *
 * <p>Bên vi phạm tự động bị cảnh cáo 7 ngày với lời cảnh cáo có sẵn, tối đa một lần cho mỗi Post-report dù bị xóa nhiều
 * nội dung. Bên đó không phải nộp lại: phần bị xóa vẫn tính là đã nộp (quyết định D-26). Xóa được ở mọi trạng thái của Negotiate.
 *
 * <p>Không tìm thấy, hoặc nội dung đã bị xóa từ trước, thì ném
 * {@link vosor.server.common.ResourceNotFoundException}.
 */
public interface PostReportModeration {

	/** Chỉ xóa được câu trả lời văn bản; điểm sao không phải nội dung vi phạm (BR26). */
	void removeAnswer(long answerId, long adminId, long violationReportId);

	void removeEvidence(long evidenceId, long adminId, long violationReportId);

}

package vosor.server.account;

import org.jspecify.annotations.Nullable;

/** Cảnh cáo và chặn tổ chức, cho module khác gọi trong giao dịch xử lý vi phạm của mình (UC38, UC44). */
public interface AccountSanctions {

	/**
	 * Cảnh cáo tổ chức (BR34).
	 *
	 * @throws vosor.server.common.ResourceNotFoundException nếu tổ chức không tồn tại hoặc chưa xác thực email
	 */
	void warn(long accountId, long adminId, WarningNotice notice, WarningCause cause);

	/**
	 * Chặn tổ chức (BR03).
	 *
	 * @param violationReportId báo cáo dẫn tới việc chặn, nếu có
	 * @throws vosor.server.common.BusinessException 409 {@code ALREADY_BLOCKED} nếu tổ chức đang bị chặn
	 */
	void block(long accountId, long adminId, String reason, @Nullable Long violationReportId);

}

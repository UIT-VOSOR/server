package vosor.server.account;

import org.jspecify.annotations.Nullable;

/**
 * Nguồn gốc của cảnh cáo và đối tượng liên quan.
 *
 * @param referenceId id báo cáo, bài đăng hoặc phiên Present tùy {@code reason}; {@code null} với các nguồn khác
 */
public record WarningCause(WarningReason reason, @Nullable Long referenceId) {

	public static WarningCause violationReport(long reportId) {
		return new WarningCause(WarningReason.VIOLATION_REPORT, reportId);
	}

	public static WarningCause postDeleted(long postId) {
		return new WarningCause(WarningReason.POST_DELETED, postId);
	}

}

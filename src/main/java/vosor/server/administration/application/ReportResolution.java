package vosor.server.administration.application;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.account.WarningNotice;
import vosor.server.administration.ReportAction;

/**
 * Quyết định xử lý báo cáo.
 *
 * @param warning bắt buộc khi có {@link ReportAction#WARN}
 * @param blockReason bắt buộc khi có {@link ReportAction#BLOCK}
 */
public record ReportResolution(Set<ReportAction> actions, @Nullable WarningNotice warning,
		@Nullable String blockReason, @Nullable String note) {

	/** Thông tin kèm theo khớp với các biện pháp đã chọn. */
	boolean isComplete() {
		return actions.contains(ReportAction.WARN) == (warning != null)
				&& actions.contains(ReportAction.BLOCK) == (blockReason != null);
	}

}

package vosor.server.administration.adapter.in.web;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import vosor.server.account.WarningNotice;
import vosor.server.administration.ReportAction;
import vosor.server.administration.application.ReportResolution;
import vosor.server.common.TextInput;

record ResolveReportRequest(
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Schema(description = """
				PORTFOLIO: WARN hoặc BLOCK. POST: DELETE_POST và WARN; bài đã bị xóa từ trước thì chỉ WARN""")
		Set<@NotNull ReportAction> actions,
		@Valid @Schema(description = "Bắt buộc khi có WARN, ngược lại để trống") @Nullable WarningInput warning,
		@Schema(description = "Bắt buộc khi có BLOCK, ngược lại để trống") @Nullable String blockReason,
		@Schema(description = "Ghi chú nội bộ của Quản trị viên") @Nullable String note) {

	record WarningInput(
			@NotBlank(message = ValidationMessages.REQUIRED)
			@Schema(description = "Lời cảnh cáo, hiển thị công khai trên portfolio") String message,
			@NotNull(message = ValidationMessages.REQUIRED)
			@Min(value = WarningNotice.MIN_DAYS, message = WarningNotice.TOO_SHORT)
			@Max(value = WarningNotice.MAX_DAYS, message = WarningNotice.TOO_LONG)
			@Schema(description = "Thời hạn, tính bằng ngày") Integer durationDays) {
	}

	ReportResolution toResolution() {
		return new ReportResolution(actions,
				warning != null ? new WarningNotice(warning.message(), warning.durationDays()) : null,
				TextInput.blankToNull(blockReason), note);
	}

}

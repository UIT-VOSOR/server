package vosor.server.marketplace.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import vosor.server.account.WarningNotice;

/** Xóa bài bắt buộc kèm cảnh cáo chủ bài (BR01). */
record DeletePostRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "Lời cảnh cáo, hiển thị công khai trên portfolio") String message,
		@NotNull(message = ValidationMessages.REQUIRED)
		@Min(value = WarningNotice.MIN_DAYS, message = WarningNotice.TOO_SHORT)
		@Max(value = WarningNotice.MAX_DAYS, message = WarningNotice.TOO_LONG)
		@Schema(description = "Thời hạn cảnh cáo, tính bằng ngày") Integer durationDays) {

	WarningNotice toNotice() {
		return new WarningNotice(message, durationDays);
	}

}

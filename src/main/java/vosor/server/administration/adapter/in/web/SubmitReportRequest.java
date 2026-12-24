package vosor.server.administration.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import vosor.server.administration.ReportTargetType;

record SubmitReportRequest(
		@NotNull(message = ValidationMessages.REQUIRED) ReportTargetType targetType,
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "PORTFOLIO: id tài khoản tổ chức; POST: id bài đăng") Long targetId,
		@NotBlank(message = ValidationMessages.REASON_REQUIRED) String reason) {
}

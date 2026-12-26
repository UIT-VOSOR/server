package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record ContractUploadRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "application/pdf hoặc "
				+ "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
				example = "application/pdf") String contentType,
		@Schema(description = "Kích thước file theo byte, tối đa 10MB") long size) {
}

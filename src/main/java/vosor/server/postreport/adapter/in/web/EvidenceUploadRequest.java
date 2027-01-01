package vosor.server.postreport.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record EvidenceUploadRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "image/jpeg hoặc image/png", example = "image/png") String contentType,
		@Schema(description = "Kích thước file theo byte, tối đa 5MB") long size) {
}

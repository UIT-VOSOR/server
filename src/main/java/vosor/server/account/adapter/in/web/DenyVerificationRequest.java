package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record DenyVerificationRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "Lý do từ chối, tổ chức sẽ thấy") String reason) {
}

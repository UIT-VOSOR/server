package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record BlockRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "Lý do chặn, sẽ được nêu trong email gửi đối tác của tổ chức") String reason) {
}

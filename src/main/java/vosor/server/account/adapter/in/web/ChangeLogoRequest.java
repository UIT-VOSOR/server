package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record ChangeLogoRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "uploadKey nhận được khi xin URL tải lên") String uploadKey) {
}

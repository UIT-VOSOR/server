package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record ResendVerificationRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG)
		@Email(regexp = ValidationMessages.EMAIL_PATTERN, message = ValidationMessages.INVALID_EMAIL)
		@Schema(example = "clb@example.com") String email) {
}

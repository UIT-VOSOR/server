package vosor.server.account.adapter.in.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

record FieldRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG) String name,
		@Size(max = 500, message = ValidationMessages.TOO_LONG) @Nullable String description) {
}

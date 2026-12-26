package vosor.server.negotiate.adapter.in.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

record CompletionDeadlineRequest(
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "Sau ngày hiện tại (giờ Việt Nam)") LocalDate completionDeadline) {
}

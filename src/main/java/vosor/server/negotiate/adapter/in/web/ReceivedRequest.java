package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

record ReceivedRequest(
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "true: đã nhận đủ (tick); false: bỏ tick") Boolean received) {
}

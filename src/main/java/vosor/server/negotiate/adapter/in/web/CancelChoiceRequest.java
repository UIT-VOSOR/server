package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

record CancelChoiceRequest(
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "true: chọn Hủy; false: bỏ chọn") Boolean selected) {
}

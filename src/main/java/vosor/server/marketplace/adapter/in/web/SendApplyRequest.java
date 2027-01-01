package vosor.server.marketplace.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

record SendApplyRequest(
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "Proposal của Volunteer, đang Open") Long proposalId) {
}

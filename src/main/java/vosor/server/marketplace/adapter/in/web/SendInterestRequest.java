package vosor.server.marketplace.adapter.in.web;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

record SendInterestRequest(
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Schema(description = "Các Package của Sponsor, đang Open; chỉ để Volunteer tham khảo")
		Set<@NotNull Long> packageIds) {
}

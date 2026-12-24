package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

record LinkTokenRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "Giá trị token trong link của email") String token) {

	/** Không để token lọt vào log. */
	@Override
	public String toString() {
		return "LinkTokenRequest[]";
	}

}

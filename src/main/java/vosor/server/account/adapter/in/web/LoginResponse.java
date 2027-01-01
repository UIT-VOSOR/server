package vosor.server.account.adapter.in.web;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.application.IssuedSession;

record LoginResponse(
		CurrentUserResponse user,
		@Schema(description = "Thời điểm phiên hết hạn") Instant expiresAt,
		@Schema(description = "Token phiên, chỉ có khi client = MOBILE; Web nhận token qua cookie HttpOnly")
		@Nullable String token) {

	/** Token nằm trong cookie, không đưa vào body. */
	static LoginResponse withoutToken(IssuedSession session) {
		return new LoginResponse(CurrentUserResponse.of(session.user()), session.expiresAt(), null);
	}

	static LoginResponse withToken(IssuedSession session) {
		return new LoginResponse(CurrentUserResponse.of(session.user()), session.expiresAt(), session.token());
	}

	/** Không để token lọt vào log. */
	@Override
	public String toString() {
		return "LoginResponse[user=%s, expiresAt=%s]".formatted(user, expiresAt);
	}

}

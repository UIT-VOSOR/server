package vosor.server.account.application;

import java.time.Duration;
import java.time.Instant;

import vosor.server.common.AuthenticatedUser;

/** Phiên vừa tạo; {@code token} chỉ xuất hiện ở đây, không lưu trong CSDL. */
public record IssuedSession(AuthenticatedUser user, String token, Instant expiresAt, Duration timeToLive) {

	/** Không để token lọt vào log. */
	@Override
	public String toString() {
		return "IssuedSession[user=%s, expiresAt=%s]".formatted(user, expiresAt);
	}

}

package vosor.server.account.domain;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/** Một lần cảnh cáo (BR34, BR35). */
public record WarningPeriod(String message, Instant startedAt, Instant expiresAt, @Nullable Instant removedAt) {

	/** Chưa bị gỡ và chưa hết hạn. */
	public boolean isActive(Instant now) {
		return removedAt == null && now.isBefore(expiresAt);
	}

	/** Thời điểm hết hiệu lực: khi được gỡ, hoặc khi hết hạn. */
	public Instant endsAt() {
		return removedAt != null ? removedAt : expiresAt;
	}

}

package vosor.server.account.domain;

import java.time.Duration;
import java.time.Instant;

import org.jspecify.annotations.Nullable;

/** Một lần cảnh cáo (BR34, BR35). */
public record WarningPeriod(String message, Instant startedAt, Instant expiresAt, @Nullable Instant removedAt) {

	/** Thời gian tối thiểu cảnh cáo phải hiển thị trước khi được gỡ thủ công. */
	private static final Duration MIN_DISPLAY = Duration.ofDays(7);

	/** Chưa bị gỡ và chưa hết hạn. */
	public boolean isActive(Instant now) {
		return removedAt == null && now.isBefore(expiresAt);
	}

	/** Gỡ thủ công được: đang hiệu lực và đã qua 7 ngày (BR34). */
	public boolean isRemovable(Instant now) {
		return isActive(now) && !now.isBefore(startedAt.plus(MIN_DISPLAY));
	}

	/** Thời điểm hết hiệu lực: khi được gỡ, hoặc khi hết hạn. */
	public Instant endsAt() {
		return removedAt != null ? removedAt : expiresAt;
	}

}

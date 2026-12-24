package vosor.server.common;

import java.time.Duration;

import org.springframework.http.HttpStatus;

/** Vượt ngưỡng tần suất – trả về 429 kèm header {@code Retry-After}. */
public class RateLimitExceededException extends BusinessException {

	private final Duration retryAfter;

	public RateLimitExceededException(Duration retryAfter) {
		this(retryAfter, "Bạn thao tác quá nhanh. Vui lòng thử lại sau.");
	}

	/** Dùng khi SRS quy định thông điệp riêng cho thao tác. */
	public RateLimitExceededException(Duration retryAfter, String message) {
		super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", message);
		this.retryAfter = retryAfter;
	}

	public Duration getRetryAfter() {
		return retryAfter;
	}

	/** Số giây cần chờ, làm tròn lên. */
	public long getRetryAfterSeconds() {
		return Math.max(1, retryAfter.plusNanos(999_999_999).toSeconds());
	}

}

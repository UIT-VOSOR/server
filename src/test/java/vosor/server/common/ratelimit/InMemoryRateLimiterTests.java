package vosor.server.common.ratelimit;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import vosor.server.common.RateLimit;
import vosor.server.common.RateLimitExceededException;
import vosor.server.common.ScheduledJobRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

class InMemoryRateLimiterTests {

	final AtomicLong clock = new AtomicLong(Long.MAX_VALUE - 1000);

	final InMemoryRateLimiter limiter = new InMemoryRateLimiter((name, task) -> {
		task.run();
		return ScheduledJobRunner.Outcome.COMPLETED;
	}, clock::get);

	/** Ngưỡng đã chốt trong ASR-07. */
	@ParameterizedTest
	@CsvSource({ "LOGIN,10,60", "PASSWORD_RESET,3,3600", "VERIFICATION_RESEND_INTERVAL,1,60",
			"VERIFICATION_RESEND,3,3600", "GUEST_API,100,60", "AI_ASSISTANT,10,60" })
	void allowsExactlyTheAgreedNumberOfCalls(RateLimit limit, int permits, long windowSeconds) {
		for (int i = 0; i < permits; i++) {
			limiter.acquire(limit, "a");
		}
		assertThatExceptionOfType(RateLimitExceededException.class).isThrownBy(() -> limiter.acquire(limit, "a"))
				.satisfies(ex -> assertThat(ex.getRetryAfterSeconds()).isEqualTo(windowSeconds));

		advance(Duration.ofSeconds(windowSeconds));
		assertThatNoException().isThrownBy(() -> limiter.acquire(limit, "a"));
	}

	@Test
	void windowSlidesInsteadOfResetting() {
		limiter.acquire(RateLimit.PASSWORD_RESET, "a");
		advance(Duration.ofMinutes(50));
		limiter.acquire(RateLimit.PASSWORD_RESET, "a");
		limiter.acquire(RateLimit.PASSWORD_RESET, "a");
		advance(Duration.ofMinutes(10));

		limiter.acquire(RateLimit.PASSWORD_RESET, "a");
		assertThatExceptionOfType(RateLimitExceededException.class)
				.isThrownBy(() -> limiter.acquire(RateLimit.PASSWORD_RESET, "a"))
				.satisfies(ex -> assertThat(ex.getRetryAfterSeconds()).isEqualTo(50 * 60));
	}

	@Test
	void keysAndLimitsAreIndependent() {
		for (int i = 0; i < 10; i++) {
			limiter.acquire(RateLimit.LOGIN, "a");
		}
		assertThatNoException().isThrownBy(() -> limiter.acquire(RateLimit.LOGIN, "b"));
		assertThatNoException().isThrownBy(() -> limiter.acquire(RateLimit.GUEST_API, "a"));
	}

	@Test
	void concurrentCallsDoNotExceedLimit() {
		AtomicInteger allowed = new AtomicInteger();
		IntStream.range(0, 1000).parallel().forEach(i -> {
			try {
				limiter.acquire(RateLimit.GUEST_API, "a");
				allowed.incrementAndGet();
			}
			catch (RateLimitExceededException ex) {
				// hết lượt
			}
		});
		assertThat(allowed).hasValue(100);
	}

	@Test
	void cleanUpForgetsOnlyIdleKeys() {
		limiter.acquire(RateLimit.LOGIN, "cũ");
		advance(Duration.ofMinutes(1));
		limiter.acquire(RateLimit.LOGIN, "mới");

		limiter.cleanUp();

		assertThat(limiter.trackedKeys()).isEqualTo(1);
	}

	private void advance(Duration duration) {
		clock.addAndGet(duration.toNanos());
	}

}

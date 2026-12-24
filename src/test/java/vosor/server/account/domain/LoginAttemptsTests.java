package vosor.server.account.domain;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Khóa tạm (UC02-BR1): sai 5 lần trong 15 phút thì khóa 15 phút. */
class LoginAttemptsTests {

	static final Instant START = Instant.parse("2027-01-01T00:00:00Z");

	final LoginAttempts attempts = new LoginAttempts();

	@Test
	void locksOnFifthFailureForFifteenMinutes() {
		for (int i = 0; i < 4; i++) {
			assertThat(failAt(START.plusSeconds(i))).isFalse();
		}
		Instant fifth = START.plusSeconds(4);
		assertThat(failAt(fifth)).isTrue();

		assertThat(attempts.tryBegin(fifth.plus(Duration.ofMinutes(15)).minusMillis(1))).isFalse();
		assertThat(attempts.tryBegin(fifth.plus(Duration.ofMinutes(15)))).isTrue();
	}

	@Test
	void failuresOutsideWindowDoNotCount() {
		for (int i = 0; i < 4; i++) {
			failAt(START);
		}
		assertThat(failAt(START.plus(Duration.ofMinutes(15)))).isFalse();
	}

	@Test
	void retryingWhileLockedDoesNotExtendLock() {
		for (int i = 0; i < 5; i++) {
			failAt(START);
		}
		assertThat(attempts.tryBegin(START.plus(Duration.ofMinutes(14)))).isFalse();
		assertThat(attempts.tryBegin(START.plus(Duration.ofMinutes(15)))).isTrue();
	}

	@Test
	void concurrentAttemptsAreLimitedBeforePasswordCheck() {
		for (int i = 0; i < 5; i++) {
			assertThat(attempts.tryBegin(START)).isTrue();
		}
		assertThat(attempts.tryBegin(START)).isFalse();
	}

	@Test
	void expiresWhenNothingIsLeftToRemember() {
		failAt(START);
		assertThat(attempts.isExpired(START.plus(Duration.ofMinutes(14)))).isFalse();
		assertThat(attempts.isExpired(START.plus(Duration.ofMinutes(15)))).isTrue();
	}

	private boolean failAt(Instant now) {
		assertThat(attempts.tryBegin(now)).isTrue();
		return attempts.fail(now);
	}

}

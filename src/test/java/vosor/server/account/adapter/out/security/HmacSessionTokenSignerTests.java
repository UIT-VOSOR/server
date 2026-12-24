package vosor.server.account.adapter.out.security;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class HmacSessionTokenSignerTests {

	static final Instant EXPIRES_AT = Instant.parse("2027-01-08T00:00:00Z");

	static final Instant BEFORE = EXPIRES_AT.minusSeconds(1);

	final HmacSessionTokenSigner signer = new HmacSessionTokenSigner(new AuthProperties("a".repeat(32)));

	@Test
	void verifiesOwnTokenUntilItExpires() {
		String token = signer.sign(42, EXPIRES_AT);

		assertThat(signer.verify(token, BEFORE)).hasValue(42);
		assertThat(signer.verify(token, EXPIRES_AT)).isEmpty();
	}

	@Test
	void rejectsChangedSessionIdOrExpiry() {
		String token = signer.sign(42, EXPIRES_AT);

		assertThat(signer.verify(token.replaceFirst("42", "43"), BEFORE)).isEmpty();
		assertThat(signer.verify(token.replaceFirst("\\.\\d+", "." + EXPIRES_AT.plusSeconds(99).getEpochSecond()),
				BEFORE)).isEmpty();
	}

	@Test
	void rejectsTokenSignedWithAnotherKey() {
		String token = new HmacSessionTokenSigner(new AuthProperties("b".repeat(32))).sign(42, EXPIRES_AT);

		assertThat(signer.verify(token, BEFORE)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", ".", "..", "42", "42.99999999999", "42.99999999999.", "abc.def.ghi" })
	void rejectsMalformedToken(String token) {
		assertThat(signer.verify(token, BEFORE)).isEmpty();
	}

	@Test
	void refusesShortSecret() {
		assertThatIllegalStateException()
				.isThrownBy(() -> new HmacSessionTokenSigner(new AuthProperties("a".repeat(31))));
	}

}

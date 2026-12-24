package vosor.server.account.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordPolicyTests {

	@ParameterizedTest
	@ValueSource(strings = { "matkhau1", "12345678a", "mật khẩu dài 1" })
	void acceptsLettersAndDigits(String password) {
		assertThat(PasswordPolicy.isStrong(password)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "matkha1", "matkhaudai", "1234567890" })
	void rejectsShortOrSingleKind(String password) {
		assertThat(PasswordPolicy.isStrong(password)).isFalse();
	}

	@Test
	void limitsLengthInBytes() {
		assertThat(PasswordPolicy.isTooLong("a".repeat(72))).isFalse();
		assertThat(PasswordPolicy.isTooLong("a".repeat(73))).isTrue();
		assertThat(PasswordPolicy.isTooLong("ậ".repeat(25))).isTrue();
	}

}

package vosor.server.account.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class EmailAddressTests {

	@ParameterizedTest
	@CsvSource({ "clb@example.com,cl***@example.com", "a@example.com,a***@example.com", "matkhau123,***",
			"@example.com,***", "p@ss word,***" })
	void masksEmailForLogs(String email, String expected) {
		assertThat(EmailAddress.mask(email)).isEqualTo(expected);
	}

}

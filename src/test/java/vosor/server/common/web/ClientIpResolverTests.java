package vosor.server.common.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ClientIpResolverTests {

	static final String SECRET = "khoa-dung-chung";

	static final String EDGE_SECRET = "khoa-cloudflare";

	final ClientIpResolver production = new ClientIpResolver(new ClientIpProperties(true, EDGE_SECRET, SECRET));

	final MockHttpServletRequest request = new MockHttpServletRequest();

	ClientIpResolverTests() {
		request.setRemoteAddr("172.18.0.5");
	}

	@Test
	void trustsCloudflareHeaderOnlyWithCorrectSecret() {
		request.addHeader("CF-Connecting-IP", "203.0.113.7");
		assertThat(production.resolve(request)).isEqualTo("172.18.0.5");

		fromCloudflare();
		assertThat(production.resolve(request)).isEqualTo("203.0.113.7");
		assertThat(new ClientIpResolver(new ClientIpProperties(false, EDGE_SECRET, null)).resolve(request)).isEqualTo("172.18.0.5");
	}

	@Test
	void trustsForwardedIpOnlyWithCorrectSecret() {
		fromCloudflare();
		request.addHeader("CF-Connecting-IP", "203.0.113.7");
		request.addHeader("X-Vosor-Client-Ip", "198.51.100.9");
		assertThat(production.resolve(request)).isEqualTo("203.0.113.7");

		request.addHeader("X-Vosor-Proxy-Secret", SECRET);
		assertThat(production.resolve(request)).isEqualTo("198.51.100.9");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "sai" })
	void blankOrWrongSecretIsNeverAccepted(String sent) {
		request.addHeader("X-Vosor-Client-Ip", "198.51.100.9");
		request.addHeader("X-Vosor-Proxy-Secret", sent);

		assertThat(production.resolve(request)).isEqualTo("172.18.0.5");
		assertThat(new ClientIpResolver(new ClientIpProperties(true, EDGE_SECRET, "")).resolve(request)).isEqualTo("172.18.0.5");
	}

	@ParameterizedTest
	@ValueSource(strings = { "evil.example", "abc", "999.1.1.1", "1.2.3.4\nfake", ":::", "" })
	void ignoresInvalidAddress(String value) {
		fromCloudflare();
		request.addHeader("CF-Connecting-IP", value);

		assertThat(production.resolve(request)).isEqualTo("172.18.0.5");
	}

	@ParameterizedTest
	@CsvSource({ "2001:db8:1:2:aaaa::1,2001:db8:1:2:0:0:0:0/64", "2001:db8:1:2:bbbb::9,2001:db8:1:2:0:0:0:0/64",
			"::ffff:203.0.113.7,203.0.113.7" })
	void groupsIpv6ByPrefix(String value, String expected) {
		fromCloudflare();
		request.addHeader("CF-Connecting-IP", value);

		assertThat(production.resolve(request)).isEqualTo(expected);
	}

	/** Thiếu khóa thì phải dừng lúc khởi động, không âm thầm chấp nhận mọi request. */
	@ParameterizedTest
	@ValueSource(strings = { "", " " })
	void behindCloudflareRequiresSecret(String secret) {
		assertThatIllegalArgumentException().isThrownBy(() -> new ClientIpProperties(true, secret, SECRET))
				.withMessageContaining("CLOUDFLARE_ORIGIN_SECRET");
	}

	private void fromCloudflare() {
		request.addHeader("X-Vosor-Edge-Secret", EDGE_SECRET);
	}

}

package vosor.server.common.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import vosor.server.TestcontainersConfiguration;
import vosor.server.common.ApiPaths;

import static org.assertj.core.api.Assertions.assertThat;

/** Cấu hình như prod: Backend có địa chỉ công khai, đứng sau Cloudflare. */
@SpringBootTest(properties = { "vosor.client-ip.behind-cloudflare=true",
		"vosor.client-ip.cloudflare-secret=" + OriginGuardTests.CLOUDFLARE_SECRET,
		"vosor.client-ip.web-proxy-secret=" + OriginGuardTests.WEB_SECRET })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OriginGuardTests {

	static final String CLOUDFLARE_SECRET = "khoa-cloudflare";

	static final String WEB_SECRET = "khoa-web";

	static final String PUBLIC_API = ApiPaths.V1 + "/fields";

	@Autowired
	MockMvcTester mvc;

	@ParameterizedTest
	@ValueSource(strings = { PUBLIC_API, "/ws", "/actuator/metrics", "/actuator/healthz", "/khong-ton-tai" })
	void rejectsRequestBypassingCloudflare(String path) {
		assertRejected(mvc.get().uri(path).header("CF-Connecting-IP", "203.0.113.7").exchange());
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "sai", WEB_SECRET })
	void rejectsWrongCloudflareSecret(String secret) {
		assertRejected(mvc.get().uri(PUBLIC_API).header("X-Vosor-Edge-Secret", secret).exchange());
	}

	/** Cả preflight cũng không được trả lời khi không qua Cloudflare. */
	@Test
	void rejectsPreflightBypassingCloudflare() {
		assertRejected(mvc.options().uri(PUBLIC_API).header("Origin", "http://localhost:3000")
				.header("Access-Control-Request-Method", "GET").exchange());
	}

	@Test
	void acceptsRequestFromCloudflare() {
		assertThat(mvc.get().uri(PUBLIC_API).header("X-Vosor-Edge-Secret", CLOUDFLARE_SECRET)).hasStatusOk();
	}

	@Test
	void acceptsRequestFromWebServer() {
		assertThat(mvc.get().uri(PUBLIC_API).header("X-Vosor-Proxy-Secret", WEB_SECRET)).hasStatusOk();
	}

	@Test
	void healthCheckNeedsNoSecret() {
		assertThat(mvc.get().uri("/actuator/health")).hasStatusOk();
	}

	private static void assertRejected(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.FORBIDDEN).bodyJson()
				.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("ORIGIN_NOT_ALLOWED"));
	}

}

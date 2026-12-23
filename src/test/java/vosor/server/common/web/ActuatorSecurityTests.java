package vosor.server.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import vosor.server.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Endpoint actuator: health công khai (healthcheck), metrics (giám sát job định kỳ) chỉ cho ADMIN.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ActuatorSecurityTests {

	@Autowired
	MockMvcTester mvc;

	@Test
	void healthIsPublicWithoutDetails() {
		assertThat(mvc.get().uri("/actuator/health"))
				.hasStatus(HttpStatus.OK)
				.bodyJson()
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("UP"))
				.doesNotHavePath("$.components");
	}

	@Test
	void metricsRequireAuthentication() {
		assertThat(mvc.get().uri("/actuator/metrics")).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	@WithMockUser(roles = "SPONSOR")
	void metricsAreForbiddenForNonAdmin() {
		assertThat(mvc.get().uri("/actuator/metrics")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	@WithMockUser(roles = "ADMIN")
	void adminCanReadScheduledJobMetrics() {
		assertThat(mvc.get().uri("/actuator/metrics")).hasStatus(HttpStatus.OK);
	}

}

package vosor.server.common.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import vosor.server.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Đặc tả OpenAPI phục vụ được và được ghi ra {@code build/openapi/<nhóm>.json} để sinh API client.
 * Chạy riêng: {@code ./gradlew exportOpenApi}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OpenApiExportTests {

	static final Path OUTPUT_DIR = Path.of("build", "openapi");

	@Autowired
	MockMvcTester mvc;

	@ParameterizedTest
	@ValueSource(strings = { OpenApiConfig.PUBLIC_GROUP, OpenApiConfig.ADMIN_GROUP })
	void exportsOpenApiSpec(String group) throws IOException {
		MvcTestResult result = mvc.get().uri("/v3/api-docs/" + group).exchange();

		assertThat(result).hasStatusOk()
				.bodyJson()
				.hasPathSatisfying("$.openapi", v -> v.assertThat().asString().startsWith("3."))
				.hasPathSatisfying("$.info.title", v -> v.assertThat().isEqualTo("VOSOR API"));

		Files.createDirectories(OUTPUT_DIR);
		Files.writeString(OUTPUT_DIR.resolve(group + ".json"), result.getResponse().getContentAsString(),
				StandardCharsets.UTF_8);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/swagger-ui/index.html", "/v3/api-docs/swagger-config" })
	void swaggerUiIsPublic(String path) {
		assertThat(mvc.get().uri(path)).hasStatus2xxSuccessful();
	}

}

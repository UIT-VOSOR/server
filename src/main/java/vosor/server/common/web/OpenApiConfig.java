package vosor.server.common.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vosor.server.common.ApiPaths;

/**
 * Tài liệu OpenAPI, chia hai nhóm:
 * <ul>
 * <li>{@code public} – {@code /api/v1/**}: Web client, Mobile app, AI Service</li>
 * <li>{@code admin} – {@code /api/v1/admin/**}: Web admin</li>
 * </ul>
 * Swagger UI: {@code /swagger-ui.html}; đặc tả: {@code /v3/api-docs/{nhóm}}. Xuất file: {@code ./gradlew exportOpenApi}.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	static final String PUBLIC_GROUP = "public";

	static final String ADMIN_GROUP = "admin";

	@Bean
	OpenAPI vosorOpenApi() {
		return new OpenAPI().info(new Info()
				.title("VOSOR API")
				.version("v1")
				.description("API nền tảng kết nối Ban tổ chức chương trình sinh viên với Nhà tài trợ. "
						+ "Lỗi trả về theo ProblemDetail (RFC 9457); danh sách phân trang qua page, size, sort."));
	}

	@Bean
	GroupedOpenApi publicApi() {
		return GroupedOpenApi.builder()
				.group(PUBLIC_GROUP)
				.displayName("VOSOR API")
				.pathsToMatch(ApiPaths.V1 + "/**")
				.pathsToExclude(ApiPaths.ADMIN_V1 + "/**")
				.build();
	}

	@Bean
	GroupedOpenApi adminApi() {
		return GroupedOpenApi.builder()
				.group(ADMIN_GROUP)
				.displayName("VOSOR Admin API")
				.pathsToMatch(ApiPaths.ADMIN_V1 + "/**")
				.build();
	}

}

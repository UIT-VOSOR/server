package vosor.server.common.web;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.models.GroupedOpenApi;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vosor.server.common.ApiPaths;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.Viewer;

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

	private static final String BEARER_SCHEME = "bearer";

	static {
		// Hai kiểu này do argument resolver cung cấp, không phải body hay query object
		SpringDocUtils.getConfig().addRequestWrapperToIgnore(CursorPageRequest.class, Viewer.class);
	}

	@Bean
	OpenAPI vosorOpenApi() {
		return new OpenAPI().components(new Components()
				.addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
						.type(SecurityScheme.Type.HTTP).scheme("bearer")
						.description("Token phiên trong header, dùng cho Mobile app và AI Service"))
				.addSecuritySchemes(DefaultSessionCookies.ORGANIZATION_COOKIE,
						cookieScheme(DefaultSessionCookies.ORGANIZATION_COOKIE, "Cookie phiên của tổ chức (Web client)"))
				.addSecuritySchemes(DefaultSessionCookies.ADMIN_COOKIE,
						cookieScheme(DefaultSessionCookies.ADMIN_COOKIE, "Cookie phiên của Quản trị viên (Web admin)")))
				.info(new Info()
				.title("VOSOR API")
				.version("v1")
				.description("API nền tảng kết nối Volunteer (tổ chức tình nguyện) với Sponsor (nhà tài trợ). "
						+ "Lỗi trả về theo ProblemDetail (RFC 9457). Danh sách của API người dùng phân trang theo "
						+ "con trỏ qua cursor, size (trả về content, nextCursor); API quản trị phân trang qua "
						+ "page, size, sort."));
	}

	private static SecurityScheme cookieScheme(String cookieName, String description) {
		return new SecurityScheme().type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name(cookieName)
				.description(description);
	}

	/** Endpoint của nhóm cần token phiên trong header hoặc trong cookie, trừ endpoint tự khai báo khác. */
	private static OpenApiCustomizer requireSession(String cookieScheme) {
		return openApi -> openApi.security(List.of(
				new SecurityRequirement().addList(BEARER_SCHEME),
				new SecurityRequirement().addList(cookieScheme)));
	}

	/** Mô tả hai tham số query {@code cursor}, {@code size} cho các endpoint nhận {@link CursorPageRequest}. */
	@Bean
	GlobalOperationCustomizer cursorPageParameters() {
		return (operation, handlerMethod) -> {
			boolean paged = Arrays.stream(handlerMethod.getMethodParameters())
					.anyMatch(parameter -> CursorPageRequest.class.equals(parameter.getParameterType()));
			if (paged) {
				operation.addParametersItem(new Parameter()
						.in("query")
						.name(CursorPageRequestArgumentResolver.CURSOR_PARAM)
						.description("Giá trị nextCursor của trang trước; bỏ trống để lấy trang đầu")
						.schema(new StringSchema()));
				operation.addParametersItem(new Parameter()
						.in("query")
						.name(CursorPageRequestArgumentResolver.SIZE_PARAM)
						.description("Số phần tử mỗi trang, tối đa " + CursorPageRequest.MAX_SIZE)
						.schema(new IntegerSchema()._default(CursorPageRequest.DEFAULT_SIZE)
								.minimum(BigDecimal.ONE)
								.maximum(BigDecimal.valueOf(CursorPageRequest.MAX_SIZE))));
			}
			return operation;
		};
	}

	@Bean
	GroupedOpenApi publicApi() {
		return GroupedOpenApi.builder()
				.group(PUBLIC_GROUP)
				.displayName("VOSOR API")
				.pathsToMatch(ApiPaths.V1 + "/**")
				.pathsToExclude(ApiPaths.ADMIN_V1 + "/**")
				.addOpenApiCustomizer(requireSession(DefaultSessionCookies.ORGANIZATION_COOKIE))
				.build();
	}

	@Bean
	GroupedOpenApi adminApi() {
		return GroupedOpenApi.builder()
				.group(ADMIN_GROUP)
				.displayName("VOSOR Admin API")
				.pathsToMatch(ApiPaths.ADMIN_V1 + "/**")
				.addOpenApiCustomizer(requireSession(DefaultSessionCookies.ADMIN_COOKIE))
				.build();
	}

}

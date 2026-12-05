package vosor.server.common.web;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lớp API chung: định dạng lỗi ProblemDetail, validation, phân trang/sắp xếp, CORS và phân vùng bảo mật.
 */
@WebMvcTest(controllers = { ApiLayerTests.SampleController.class, ApiLayerTests.SampleAdminController.class })
@Import({ SecurityConfig.class, WebConfig.class, ProblemDetailSecurityHandler.class })
@TestPropertySource(properties = "vosor.cors.allowed-origins=http://localhost:3000")
@ActiveProfiles(ApiLayerTests.PROFILE)
class ApiLayerTests {

	/** Controller mẫu chỉ được nạp trong test này, không lọt vào context của các test khác (và file OpenAPI). */
	static final String PROFILE = "api-layer-test";

	@Autowired
	MockMvcTester mvc;

	@Nested
	@WithMockUser
	class ErrorFormat {

		@Test
		void businessExceptionBecomesProblemDetail() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples/42"))
					.hasStatus(HttpStatus.NOT_FOUND)
					.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
					.bodyJson()
					.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo(404))
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("NOT_FOUND"))
					.hasPathSatisfying("$.detail", v -> v.assertThat().isEqualTo("Không tìm thấy mẫu với id 42"))
					.hasPathSatisfying("$.instance", v -> v.assertThat().isEqualTo(ApiPaths.V1 + "/samples/42"));
		}

		@Test
		void customBusinessCodeIsKept() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples/conflict"))
					.hasStatus(HttpStatus.CONFLICT)
					.bodyJson()
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("SAMPLE_LOCKED"));
		}

		@Test
		void invalidBodyListsFieldErrors() {
			assertThat(mvc.post().uri(ApiPaths.V1 + "/samples")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"name\": \" \", \"quantity\": -1}"))
					.hasStatus(HttpStatus.BAD_REQUEST)
					.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
					.bodyJson()
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("VALIDATION_FAILED"))
					.hasPathSatisfying("$.errors[*].field",
							v -> v.assertThat().asInstanceOf(InstanceOfAssertFactories.LIST).containsExactlyInAnyOrder("name", "quantity"));
		}

		@Test
		void invalidPathVariableListsParameterError() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples/0"))
					.hasStatus(HttpStatus.BAD_REQUEST)
					.bodyJson()
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("VALIDATION_FAILED"))
					.hasPathSatisfying("$.errors[0].field", v -> v.assertThat().isEqualTo("id"));
		}

		@Test
		void malformedJsonIsBadRequest() {
			assertThat(mvc.post().uri(ApiPaths.V1 + "/samples")
					.contentType(MediaType.APPLICATION_JSON)
					.content("{not json"))
					.hasStatus(HttpStatus.BAD_REQUEST)
					.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
					.bodyJson()
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("BAD_REQUEST"));
		}

		@Test
		void unknownPathIsNotFoundProblem() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/does-not-exist"))
					.hasStatus(HttpStatus.NOT_FOUND)
					.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		}

		@Test
		void unexpectedErrorHidesInternals() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples/boom"))
					.hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
					.bodyJson()
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("INTERNAL_ERROR"))
					.doesNotHavePath("$.trace")
					.hasPathSatisfying("$.detail", v -> v.assertThat().asString().doesNotContain("secret"));
		}

	}

	@Nested
	@WithMockUser
	class Pagination {

		@Test
		void pageIsSerializedAsPagedModel() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples?page=1&size=2&sort=name,desc"))
					.hasStatusOk()
					.bodyJson()
					.hasPathSatisfying("$.content[0]", v -> v.assertThat().isEqualTo("page=1,size=2,sort=name: DESC"))
					.hasPathSatisfying("$.page.number", v -> v.assertThat().isEqualTo(1))
					.hasPathSatisfying("$.page.size", v -> v.assertThat().isEqualTo(2))
					.hasPathSatisfying("$.page.totalElements", v -> v.assertThat().isEqualTo(5))
					.hasPathSatisfying("$.page.totalPages", v -> v.assertThat().isEqualTo(3));
		}

		@Test
		void pageSizeIsCappedAndDefaulted() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples?size=1000"))
					.bodyJson()
					.hasPathSatisfying("$.page.size", v -> v.assertThat().isEqualTo(100));
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples"))
					.bodyJson()
					.hasPathSatisfying("$.page.size", v -> v.assertThat().isEqualTo(20));
		}

	}

	@Nested
	class Security {

		@Test
		void anonymousGetsUnauthorizedProblem() {
			assertThat(mvc.get().uri(ApiPaths.V1 + "/samples/42"))
					.hasStatus(HttpStatus.UNAUTHORIZED)
					.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
					.bodyJson()
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("UNAUTHORIZED"));
		}

		@Test
		@WithMockUser(roles = "SPONSOR")
		void nonAdminGetsForbiddenOnAdminApi() {
			assertThat(mvc.get().uri(ApiPaths.ADMIN_V1 + "/samples"))
					.hasStatus(HttpStatus.FORBIDDEN)
					.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
					.bodyJson()
					.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("FORBIDDEN"));
		}

		@Test
		@WithMockUser(roles = "ADMIN")
		void adminReachesAdminApi() {
			assertThat(mvc.get().uri(ApiPaths.ADMIN_V1 + "/samples")).hasStatusOk();
		}

	}

	@Nested
	class Cors {

		@Test
		void allowedOriginPassesPreflight() {
			assertThat(mvc.options().uri(ApiPaths.V1 + "/samples")
					.header(HttpHeaders.ORIGIN, "http://localhost:3000")
					.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
					.hasStatusOk()
					.hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000")
					.hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");
		}

		@Test
		void unknownOriginIsRejected() {
			assertThat(mvc.options().uri(ApiPaths.V1 + "/samples")
					.header(HttpHeaders.ORIGIN, "https://evil.example")
					.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
					.hasStatus(HttpStatus.FORBIDDEN)
					.doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
		}

	}

	record SampleRequest(@NotBlank String name, @Positive int quantity) {
	}

	@RestController
	@Profile(PROFILE)
	@RequestMapping(ApiPaths.V1 + "/samples")
	static class SampleController {

		@GetMapping
		Page<String> list(Pageable pageable) {
			return new PageImpl<>(List.of(describe(pageable)), pageable, 5);
		}

		@GetMapping("/{id}")
		String get(@PathVariable @Positive @Max(1000) long id) {
			throw new ResourceNotFoundException("mẫu", id);
		}

		@GetMapping("/conflict")
		String conflict() {
			throw new BusinessException(HttpStatus.CONFLICT, "SAMPLE_LOCKED", "Mẫu đang bị khóa");
		}

		@GetMapping("/boom")
		String boom() {
			throw new IllegalStateException("secret internal state");
		}

		@PostMapping
		String create(@Valid @RequestBody SampleRequest request) {
			return request.name();
		}

		private static String describe(Pageable pageable) {
			return "page=%d,size=%d,sort=%s".formatted(pageable.getPageNumber(), pageable.getPageSize(),
					pageable.getSort());
		}

	}

	@RestController
	@Profile(PROFILE)
	@RequestMapping(ApiPaths.ADMIN_V1 + "/samples")
	static class SampleAdminController {

		@GetMapping
		List<String> list() {
			return List.of();
		}

	}

}

package vosor.server.account;

import java.util.concurrent.atomic.AtomicInteger;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.common.ApiPaths;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Gọi API qua chuỗi filter thật. Mỗi client một IP, để không chạm giới hạn tần suất theo IP. */
public final class ApiClient {

	private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

	private final MockMvcTester mvc;

	public ApiClient(WebApplicationContext context) {
		this(context, new HttpHeaders());
	}

	/** @param headers gửi kèm mọi request, ví dụ khóa do Cloudflare gắn */
	public ApiClient(WebApplicationContext context, HttpHeaders headers) {
		int number = NEXT_IP.getAndIncrement();
		String ip = "10.1.%d.%d".formatted(number / 256, number % 256);
		this.mvc = MockMvcTester.from(context, builder -> builder.apply(springSecurity())
				.defaultRequest(get("/").headers(headers).with(request -> {
					request.setRemoteAddr(ip);
					return request;
				})).build());
	}

	/** @param path phần sau {@code /api/v1} */
	public MvcTestResult call(HttpMethod method, String path, @Nullable String token, @Nullable String json) {
		var request = mvc.method(method).uri(ApiPaths.V1 + path);
		if (token != null) {
			request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	/** Như trình duyệt: gửi token phiên trong cookie thay vì header. */
	public MvcTestResult callFromBrowser(HttpMethod method, String path, String token) {
		return mvc.method(method).uri(ApiPaths.V1 + path).cookie(new Cookie("vosor_session", token)).exchange();
	}

	public MvcTestResult post(String path, String json) {
		return call(HttpMethod.POST, path, null, json);
	}

	public MvcTestResult login(String email, String password) {
		return post("/auth/login?client=MOBILE", """
				{"email": "%s", "password": "%s"}""".formatted(email, password));
	}

	public String token(AccountFixtures.Login account) {
		return read(login(account.email(), AccountFixtures.PASSWORD), "$.token");
	}

	public String adminToken(AccountFixtures.Login admin) {
		MvcTestResult result = post("/admin/auth/login", """
				{"email": "%s", "password": "%s"}""".formatted(admin.email(), AccountFixtures.PASSWORD));
		return result.getResponse().getCookie("vosor_admin_session").getValue();
	}

	public static <T> T read(MvcTestResult result, String path) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), path);
		}
		catch (java.io.UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	public static void assertProblem(MvcTestResult result, HttpStatus status, String code) {
		assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo(code));
	}

}

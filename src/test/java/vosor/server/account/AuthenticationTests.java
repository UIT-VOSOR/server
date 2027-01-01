package vosor.server.account;

import jakarta.servlet.http.Cookie;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.TestcontainersConfiguration;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.application.SessionService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.Viewer;
import vosor.server.common.Visibility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Đăng nhập, phiên và phân quyền ba lớp (vai trò, sở hữu, trạng thái tài khoản) trên chuỗi filter và CSDL thật. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles({ "dev", AuthenticationTests.PROFILE })
class AuthenticationTests {

	/** Controller mẫu chỉ được nạp trong test này. */
	static final String PROFILE = "authentication-test";

	static final String AUTH = ApiPaths.V1 + "/auth";

	static final String ADMIN_AUTH = ApiPaths.ADMIN_V1 + "/auth";

	static final String SAMPLES = ApiPaths.V1 + "/authz-samples";

	static final String COOKIE = "vosor_session";

	static final String ADMIN_COOKIE = "vosor_admin_session";

	@Autowired
	WebApplicationContext context;

	MockMvcTester mvc;

	static int nextIp = 1;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	SessionService sessions;

	AccountFixtures fixtures;

	@BeforeEach
	void setUp() {
		fixtures = new AccountFixtures(jdbc);
		// Mỗi test một IP, để không chạm giới hạn đăng nhập theo IP
		String ip = "203.0.113." + nextIp++;
		mvc = MockMvcTester.from(context, builder -> builder.apply(springSecurity())
				.defaultRequest(get("/").with(request -> {
					request.setRemoteAddr(ip);
					return request;
				})).build());
	}

	@Nested
	class LoggingIn {

		@Test
		void webReceivesTokenOnlyInHttpOnlyCookie() {
			Login account = fixtures.account("SPONSOR");

			MvcTestResult result = login(AUTH, account.email(), AccountFixtures.PASSWORD);

			assertThat(result).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.token", v -> v.assertThat().isNull())
					.hasPathSatisfying("$.user.role", v -> v.assertThat().isEqualTo("SPONSOR"))
					.hasPathSatisfying("$.user.status", v -> v.assertThat().isEqualTo("NORMAL"));
			assertThat(result).cookies().hasCookieSatisfying(COOKIE, cookie -> {
				assertThat(cookie.isHttpOnly()).isTrue();
				assertThat(cookie.getMaxAge()).isEqualTo(7 * 24 * 3600);
				assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
			}).doesNotContainCookie(ADMIN_COOKIE);
			assertThat(mvc.get().uri(AUTH + "/me").cookie(result.getResponse().getCookie(COOKIE)))
					.hasStatusOk().bodyJson()
					.hasPathSatisfying("$.id", v -> v.assertThat().isEqualTo((int) account.id()));
		}

		@Test
		void mobileReceivesTokenInBodyWithoutCookie() throws Exception {
			Login account = fixtures.account("VOLUNTEER");

			MvcTestResult result = login(AUTH + "/login?client=MOBILE", account.email());

			assertThat(result).hasStatusOk().doesNotContainHeader(HttpHeaders.SET_COOKIE);
			assertThat(getWithBearer(AUTH + "/me", tokenOf(result))).hasStatusOk();
		}

		@Test
		void emailIsCaseInsensitive() {
			Login account = fixtures.account("VOLUNTEER");

			assertThat(login(AUTH, " " + account.email().toUpperCase() + " ", AccountFixtures.PASSWORD))
					.hasStatusOk();
		}

		@Test
		void sessionLastsSevenDays() {
			Login account = fixtures.account("VOLUNTEER");
			login(AUTH, account.email(), AccountFixtures.PASSWORD);

			assertThat(jdbc.sql("""
					select expires_at - created_at = interval '7 days' from login_sessions where account_id = ?
					""").param(account.id()).query(Boolean.class).single()).isTrue();
		}

		@Test
		void wrongPasswordAndUnknownEmailLookTheSame() {
			assertProblem(login(AUTH, fixtures.account("SPONSOR").email(), "sai-mat-khau1"), HttpStatus.UNAUTHORIZED,
					"INVALID_CREDENTIALS");
			assertProblem(login(AUTH, AccountFixtures.newEmail(), "sai-mat-khau1"), HttpStatus.UNAUTHORIZED,
					"INVALID_CREDENTIALS");
		}

		@Test
		void blankFieldsAreRejected() {
			assertProblem(login(AUTH, "", ""), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		}

		@Test
		void unverifiedEmailCannotLogIn() {
			Login account = fixtures.unverifiedAccount("VOLUNTEER");

			assertProblem(login(AUTH, account.email(), AccountFixtures.PASSWORD), HttpStatus.FORBIDDEN,
					"EMAIL_NOT_VERIFIED");
			assertProblem(login(AUTH, account.email(), "sai-mat-khau1"), HttpStatus.UNAUTHORIZED,
					"INVALID_CREDENTIALS");
		}

		@Test
		void organizationAndAdminLoginsAreSeparate() {
			assertProblem(login(ADMIN_AUTH, fixtures.account("SPONSOR").email(), AccountFixtures.PASSWORD),
					HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
			assertProblem(login(AUTH, fixtures.admin().email(), AccountFixtures.PASSWORD), HttpStatus.UNAUTHORIZED,
					"INVALID_CREDENTIALS");
		}

	}

	@Nested
	class Lockout {

		@ParameterizedTest
		@ValueSource(strings = { AUTH, ADMIN_AUTH })
		void fifthFailureLocksEvenCorrectPassword(String path) {
			String email = path.equals(AUTH) ? fixtures.account("SPONSOR").email() : fixtures.admin().email();
			for (int i = 0; i < 4; i++) {
				assertProblem(login(path, email, "sai-mat-khau1"), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
			}

			assertProblem(login(path, email, "sai-mat-khau1"), HttpStatus.TOO_MANY_REQUESTS, "LOGIN_LOCKED");
			MvcTestResult locked = login(path, email.toUpperCase(), AccountFixtures.PASSWORD);
			assertProblem(locked, HttpStatus.TOO_MANY_REQUESTS, "LOGIN_LOCKED");
			assertThat(locked).bodyJson().hasPathSatisfying("$.detail", v -> v.assertThat()
					.isEqualTo("Bạn đã nhập sai mật khẩu quá nhiều lần. Vui lòng thử lại sau 15 phút."));
		}

		@Test
		void successfulLoginResetsCounter() {
			String email = fixtures.account("SPONSOR").email();
			for (int round = 0; round < 2; round++) {
				for (int i = 0; i < 4; i++) {
					login(AUTH, email, "sai-mat-khau1");
				}
				assertThat(login(AUTH, email, AccountFixtures.PASSWORD)).hasStatusOk();
			}
		}

	}

	@Nested
	class SessionLifecycle {

		@Test
		void logoutRevokesOnlyCurrentSessionAndClearsCookie() throws Exception {
			Login account = fixtures.account("VOLUNTEER");
			String first = mobileToken(account);
			String second = mobileToken(account);

			MvcTestResult result = mvc.post().uri(AUTH + "/logout")
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + first).exchange();

			assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
			assertThat(result).cookies().hasCookieSatisfying(COOKIE, cookie -> assertThat(cookie.getMaxAge()).isZero());
			assertThat(getWithBearer(AUTH + "/me", first)).hasStatus(HttpStatus.UNAUTHORIZED);
			assertThat(getWithBearer(AUTH + "/me", second)).hasStatusOk();
		}

		@Test
		void logoutWithoutSessionStillClearsCookie() {
			assertThat(mvc.post().uri(ADMIN_AUTH + "/logout").exchange()).hasStatus(HttpStatus.NO_CONTENT)
					.cookies().hasCookieSatisfying(ADMIN_COOKIE, cookie -> assertThat(cookie.getMaxAge()).isZero());
		}

		@Test
		void closingAllSessionsRevokesEveryDevice() throws Exception {
			Login account = fixtures.account("VOLUNTEER");
			String first = mobileToken(account);
			String second = mobileToken(account);
			String other = mobileToken(fixtures.account("VOLUNTEER"));

			sessions.closeAllOfAccount(account.id());

			assertThat(getWithBearer(AUTH + "/me", first)).hasStatus(HttpStatus.UNAUTHORIZED);
			assertThat(getWithBearer(AUTH + "/me", second)).hasStatus(HttpStatus.UNAUTHORIZED);
			assertThat(getWithBearer(AUTH + "/me", other)).hasStatusOk();
		}

		@Test
		void expiredSessionIsRejectedAndCleanedUp() throws Exception {
			Login account = fixtures.account("VOLUNTEER");
			String token = mobileToken(account);
			String active = mobileToken(fixtures.account("VOLUNTEER"));
			jdbc.sql("update login_sessions set expires_at = now() where account_id = ?").param(account.id()).update();

			assertThat(getWithBearer(AUTH + "/me", token)).hasStatus(HttpStatus.UNAUTHORIZED);
			sessions.discardExpired();

			assertThat(jdbc.sql("select count(*) from login_sessions where account_id = ?").param(account.id())
					.query(Long.class).single()).isZero();
			assertThat(getWithBearer(AUTH + "/me", active)).hasStatusOk();
		}

		@Test
		void tamperedTokenIsUnauthorized() throws Exception {
			String token = mobileToken(fixtures.account("VOLUNTEER"));

			assertProblem(getWithBearer(AUTH + "/me", "9" + token), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		}

	}

	@Nested
	class Authorization {

		@Test
		void roleIsEnforced() throws Exception {
			String volunteer = mobileToken(fixtures.account("VOLUNTEER"));
			String sponsor = mobileToken(fixtures.account("SPONSOR"));

			assertThat(getWithBearer(SAMPLES + "/volunteer", volunteer)).hasStatusOk();
			assertProblem(getWithBearer(SAMPLES + "/volunteer", sponsor), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(mvc.get().uri(SAMPLES + "/volunteer").exchange(), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		}

		@Test
		void ownershipIsEnforced() throws Exception {
			Login owner = fixtures.account("VOLUNTEER");
			String other = mobileToken(fixtures.account("VOLUNTEER"));

			assertThat(put(SAMPLES + "/owned-by/" + owner.id(), mobileToken(owner))).hasStatusOk();
			assertProblem(put(SAMPLES + "/owned-by/" + owner.id(), other), HttpStatus.FORBIDDEN, "FORBIDDEN");
		}

		@Test
		void adminIsNotOwnerOfAccountWithSameId() {
			Login admin = fixtures.admin();
			Cookie cookie = login(ADMIN_AUTH, admin.email(), AccountFixtures.PASSWORD).getResponse()
					.getCookie(ADMIN_COOKIE);

			assertProblem(put(SAMPLES + "/owned-by/" + admin.id(), cookie.getValue()), HttpStatus.FORBIDDEN,
					"FORBIDDEN");
		}

		@Test
		void blockTakesEffectOnNextRequest() throws Exception {
			Login account = fixtures.account("VOLUNTEER");
			String token = mobileToken(account);
			assertThat(getWithBearer(SAMPLES + "/any", token)).hasStatusOk();

			fixtures.setStatus(account.id(), "BLOCKED");

			assertProblem(getWithBearer(SAMPLES + "/any", token), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
			assertProblem(getWithBearer(SAMPLES + "/volunteer", token), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
			assertThat(getWithBearer(AUTH + "/me", token)).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("BLOCKED"));

			fixtures.setStatus(account.id(), "NORMAL");
			assertThat(getWithBearer(SAMPLES + "/volunteer", token)).hasStatusOk();
		}

		/** Gắn hay thu hồi Verified (BR36) đổi quyền xem ngay ở request kế tiếp, không cần đăng nhập lại. */
		@Test
		void verifiedChangeTakesEffectOnNextRequest() throws Exception {
			Login account = fixtures.account("SPONSOR");
			String token = mobileToken(account);
			assertThat(getWithBearer(SAMPLES + "/can-view-verified-only", token)).bodyText().isEqualTo("false");

			fixtures.setVerified(account.id(), true);
			assertThat(getWithBearer(SAMPLES + "/can-view-verified-only", token)).bodyText().isEqualTo("true");

			fixtures.setVerified(account.id(), false);
			assertThat(getWithBearer(SAMPLES + "/can-view-verified-only", token)).bodyText().isEqualTo("false");
		}

		@Test
		void blockedAccountCanLogInAndOut() throws Exception {
			Login account = fixtures.account("SPONSOR");
			fixtures.setStatus(account.id(), "BLOCKED");

			String token = mobileToken(account);

			assertThat(mvc.post().uri(AUTH + "/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
					.hasStatus(HttpStatus.NO_CONTENT);
			assertThat(getWithBearer(AUTH + "/me", token)).hasStatus(HttpStatus.UNAUTHORIZED);
		}

		@Test
		void warnedAccountKeepsAllFeatures() throws Exception {
			Login account = fixtures.account("VOLUNTEER");
			fixtures.setStatus(account.id(), "WARNED");

			assertThat(getWithBearer(SAMPLES + "/volunteer", mobileToken(account))).hasStatusOk();
		}

	}

	@Nested
	class CookieRealms {

		@Test
		void adminApiAcceptsOnlyAdminSession() throws Exception {
			Cookie admin = login(ADMIN_AUTH, fixtures.admin().email(), AccountFixtures.PASSWORD).getResponse()
					.getCookie(ADMIN_COOKIE);

			assertThat(mvc.get().uri(ADMIN_AUTH + "/me").cookie(admin)).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.role", v -> v.assertThat().isEqualTo("ADMIN"));
			assertProblem(getWithBearer(ADMIN_AUTH + "/me", mobileToken(fixtures.account("SPONSOR"))),
					HttpStatus.FORBIDDEN, "FORBIDDEN");
		}

		@Test
		void bothCookiesInOneBrowserDoNotMix() {
			Cookie admin = login(ADMIN_AUTH, fixtures.admin().email(), AccountFixtures.PASSWORD).getResponse()
					.getCookie(ADMIN_COOKIE);
			Cookie sponsor = login(AUTH, fixtures.account("SPONSOR").email(), AccountFixtures.PASSWORD).getResponse()
					.getCookie(COOKIE);

			assertThat(mvc.get().uri(AUTH + "/me").cookie(admin, sponsor)).bodyJson()
					.hasPathSatisfying("$.role", v -> v.assertThat().isEqualTo("SPONSOR"));
			assertThat(mvc.get().uri(ADMIN_AUTH + "/me").cookie(admin, sponsor)).bodyJson()
					.hasPathSatisfying("$.role", v -> v.assertThat().isEqualTo("ADMIN"));
			assertThat(mvc.get().uri(AUTH + "/me").cookie(admin)).hasStatus(HttpStatus.UNAUTHORIZED);
		}

		/** Chống CSRF: Origin lạ bị từ chối trước khi tới controller, kể cả tên miền con khác hay Origin null. */
		@ParameterizedTest
		@ValueSource(strings = { "https://evil.example", "https://khac.brakenull.dev", "null" })
		void forgedOriginCannotUseCookie(String origin) {
			Cookie cookie = login(AUTH, fixtures.account("SPONSOR").email(), AccountFixtures.PASSWORD).getResponse()
					.getCookie(COOKIE);

			assertThat(mvc.post().uri(AUTH + "/logout").cookie(cookie).header(HttpHeaders.ORIGIN, origin))
					.hasStatus(HttpStatus.FORBIDDEN);

			assertThat(mvc.get().uri(AUTH + "/me").cookie(cookie)).hasStatusOk();
		}

	}

	private MvcTestResult login(String authPath, String email, String password) {
		return mvc.post().uri(authPath + "/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)).exchange();
	}

	private MvcTestResult login(String uri, String email) {
		return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, AccountFixtures.PASSWORD))
				.exchange();
	}

	private String mobileToken(Login account) throws Exception {
		return tokenOf(login(AUTH + "/login?client=MOBILE", account.email()));
	}

	private static String tokenOf(MvcTestResult result) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
	}

	private MvcTestResult getWithBearer(String uri, String token) {
		return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private MvcTestResult put(String uri, String token) {
		return mvc.put().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private static void assertProblem(MvcTestResult result, HttpStatus status, String code) {
		assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo(code));
	}

	@RestController
	@Profile(PROFILE)
	@RequestMapping(SAMPLES)
	static class SampleController {

		@GetMapping("/any")
		String any() {
			return "ok";
		}

		@GetMapping("/can-view-verified-only")
		String canViewVerifiedOnly(Viewer viewer) {
			return String.valueOf(viewer.canView(Visibility.VERIFIED_ONLY, 0));
		}

		@GetMapping("/volunteer")
		@PreAuthorize("hasRole('VOLUNTEER')")
		String volunteer() {
			return "ok";
		}

		@PutMapping("/owned-by/{accountId}")
		String owned(@PathVariable long accountId, @AuthenticationPrincipal AuthenticatedUser user) {
			user.requireOwner(accountId);
			return "ok";
		}

	}

}

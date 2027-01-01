package vosor.server.account;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.application.RegistrationService;
import vosor.server.common.mail.InMemoryMailTransport;
import vosor.server.common.mail.InMemoryMailTransport.SentEmail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static vosor.server.account.ApiClient.assertProblem;

/** Đăng ký, xác thực email (UC01) và quên mật khẩu (UC03), từ HTTP tới email gửi đi. */
@AccountApiTest
class RegistrationTests {

	static final Pattern LINK_TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

	static final String NEW_PASSWORD = "matkhaumoi456";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	InMemoryMailTransport mails;

	@Autowired
	RegistrationService registration;

	ApiClient api;

	AccountFixtures fixtures;

	String email;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		fixtures = new AccountFixtures(jdbc);
		email = AccountFixtures.newEmail();
	}

	@Nested
	class Registering {

		@ParameterizedTest
		@CsvSource({ "VOLUNTEER, volunteer_portfolios, org_name", "SPONSOR, sponsor_portfolios, company_name" })
		void createsAccountWithPortfolioAndSendsLink(String type, String table, String nameColumn) {
			MvcTestResult result = register(email.toUpperCase(), type, AccountFixtures.PASSWORD);

			assertThat(result).hasStatus(HttpStatus.CREATED).doesNotContainHeader("Set-Cookie");
			assertThat(jdbc.sql("""
					select p.%s from accounts a join %s p on p.account_id = a.id
					where a.email = ? and a.account_type = cast(? as account_type) and a.status = 'NORMAL'
					  and not a.is_verified and a.email_verified_at is null
					""".formatted(nameColumn, table)).params(email, type).query(String.class).single())
					.isEqualTo("CLB Tình nguyện");
			assertProblem(api.login(email, AccountFixtures.PASSWORD), HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED");

			SentEmail mail = awaitMail(email, 1);
			assertThat(mail.subject()).isEqualTo("[VOSOR] Xác thực email đăng ký tài khoản");
			awaitDeliveryRecorded(email);
			assertThat(tokenLifetime(email, "EMAIL_VERIFICATION")).isBetween(Duration.ofMinutes(15),
					Duration.ofMinutes(16));
		}

		@Test
		void linkVerifiesEmailOnce() {
			register(email, "SPONSOR", AccountFixtures.PASSWORD);
			String token = tokenIn(awaitMail(email, 1));

			assertThat(verify(token)).hasStatus(HttpStatus.NO_CONTENT);

			assertThat(api.login(email, AccountFixtures.PASSWORD)).hasStatusOk();
			assertProblem(verify(token), HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_LINK");
		}

		@Test
		void expiredOrUnknownLinkIsRejected() {
			register(email, "SPONSOR", AccountFixtures.PASSWORD);
			String token = tokenIn(awaitMail(email, 1));
			expireRegistration(email);

			assertProblem(verify(token), HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_LINK");
			assertProblem(verify("khong-ton-tai"), HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_LINK");
		}

		@Test
		void takenEmailIsRejectedCaseInsensitively() {
			String verified = fixtures.account("SPONSOR").email();
			assertProblem(register(verified.toUpperCase(), "VOLUNTEER", AccountFixtures.PASSWORD), HttpStatus.CONFLICT,
					"EMAIL_TAKEN");

			register(email, "SPONSOR", AccountFixtures.PASSWORD);
			assertProblem(register(email, "SPONSOR", AccountFixtures.PASSWORD), HttpStatus.CONFLICT, "EMAIL_TAKEN");
		}

		@Test
		void concurrentRegistrationsCreateOneAccount() {
			List<CompletableFuture<Integer>> calls = IntStream.range(0, 4)
					.mapToObj(i -> CompletableFuture.supplyAsync(() -> register(email, "SPONSOR",
							AccountFixtures.PASSWORD).getResponse().getStatus()))
					.toList();

			assertThat(calls.stream().map(CompletableFuture::join)).containsExactlyInAnyOrder(201, 409, 409, 409);
		}

		@ParameterizedTest
		@ValueSource(strings = { "ngan1", "khongcoso", "1234567890" })
		void weakPasswordIsRejected(String password) {
			assertProblem(register(email, "SPONSOR", password), HttpStatus.BAD_REQUEST, "INVALID_PASSWORD");
		}

		@Test
		void passwordLongerThanBcryptLimitIsRejected() {
			assertProblem(register(email, "SPONSOR", "a1".repeat(37)), HttpStatus.BAD_REQUEST, "INVALID_PASSWORD");
		}

		@ParameterizedTest
		@ValueSource(strings = { "", "khong-phai-email", "a@b", "a@b.com\\r\\nBcc: c@d.com" })
		void invalidEmailIsRejected(String invalid) {
			assertProblem(register(invalid, "SPONSOR", AccountFixtures.PASSWORD), HttpStatus.BAD_REQUEST,
					"VALIDATION_FAILED");
		}

		@Test
		void adminIsNotAnOrganizationType() {
			assertThat(register(email, "ADMIN", AccountFixtures.PASSWORD)).hasStatus(HttpStatus.BAD_REQUEST);
		}

	}

	/** UC01-BR9. */
	@Nested
	class ResendingVerificationLink {

		@Test
		void newLinkReplacesOldOne() {
			register(email, "SPONSOR", AccountFixtures.PASSWORD);
			String oldToken = tokenIn(awaitMail(email, 1));
			registeredTwoDaysAgo(email);

			assertThat(resend(email.toUpperCase())).hasStatus(HttpStatus.ACCEPTED);

			String newToken = tokenIn(awaitMail(email, 2));
			assertProblem(verify(oldToken), HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_LINK");
			assertThat(verify(newToken)).hasStatus(HttpStatus.NO_CONTENT);
			assertThat(api.login(email, AccountFixtures.PASSWORD)).hasStatusOk();
		}

		@Test
		void worksAfterPreviousLinkExpired() {
			register(email, "SPONSOR", AccountFixtures.PASSWORD);
			awaitMail(email, 1);
			expireRegistration(email);

			assertThat(resend(email)).hasStatus(HttpStatus.ACCEPTED);

			String token = tokenIn(awaitMail(email, 2));
			registration.discardExpired();
			assertThat(verify(token)).hasStatus(HttpStatus.NO_CONTENT);
		}

		@Test
		void unknownOrVerifiedEmailIsReported() {
			assertProblem(resend(email), HttpStatus.NOT_FOUND, "EMAIL_NOT_REGISTERED");
			assertProblem(resend(fixtures.account("SPONSOR").email()), HttpStatus.CONFLICT, "EMAIL_ALREADY_VERIFIED");
		}

		@Test
		void mustWaitAMinuteAfterRegistrationAndAfterEachResend() {
			String address = fixtures.unverifiedAccount("SPONSOR").email();
			assertResendLimited(address);

			registeredTwoDaysAgo(address);
			assertThat(resend(address)).hasStatus(HttpStatus.ACCEPTED);
			assertResendLimited(address);
		}

		private void assertResendLimited(String address) {
			MvcTestResult result = resend(address);
			assertProblem(result, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED");
			assertThat(ApiClient.<String>read(result, "$.detail"))
					.isEqualTo("Bạn đã yêu cầu gửi lại quá nhiều lần. Vui lòng thử lại sau.");
			assertThat(Integer.parseInt(result.getResponse().getHeader("Retry-After"))).isBetween(1, 60);
		}

	}

	/** UC01-BR1, BR8: link mới nhất hết hạn thì xóa tài khoản chưa xác thực, email đăng ký lại được. */
	@Nested
	class ExpiredRegistrations {

		@Test
		void emailCanRegisterAgainRightAfterLinkExpires() {
			register(email, "SPONSOR", AccountFixtures.PASSWORD);
			awaitMail(email, 1);
			expireRegistration(email);

			assertThat(register(email, "VOLUNTEER", NEW_PASSWORD)).hasStatus(HttpStatus.CREATED);

			assertThat(verify(tokenIn(awaitMail(email, 2)))).hasStatus(HttpStatus.NO_CONTENT);
			assertThat(api.login(email, NEW_PASSWORD)).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.user.role", v -> v.assertThat().isEqualTo("VOLUNTEER"));
		}

		@Test
		void cleanupDeletesOnlyExpiredUnverifiedAccounts() {
			Login expired = fixtures.unverifiedAccount("SPONSOR");
			Login verified = fixtures.account("SPONSOR");
			Login recent = fixtures.unverifiedAccount("SPONSOR");
			Login linkStillValid = fixtures.unverifiedAccount("SPONSOR");
			Login warned = fixtures.unverifiedAccount("SPONSOR");
			for (Login account : List.of(expired, verified, linkStillValid, warned)) {
				registeredTwoDaysAgo(account.email());
			}
			jdbc.sql("""
					insert into auth_tokens (account_id, purpose, token_hash, expires_at)
					values (?, 'EMAIL_VERIFICATION', gen_random_uuid()::text, now() + interval '1 hour')
					""").param(linkStillValid.id()).update();
			// Link cũ đã bị vô hiệu thì không giữ tài khoản lại, dù chưa tới hạn
			jdbc.sql("""
					insert into auth_tokens (account_id, purpose, token_hash, expires_at, used_at)
					values (?, 'EMAIL_VERIFICATION', gen_random_uuid()::text, now() + interval '1 hour', now())
					""").param(expired.id()).update();
			jdbc.sql("""
					insert into warnings (account_id, admin_id, message, expires_at)
					values (?, ?, 'Cảnh cáo', now() + interval '7 days')
					""").params(warned.id(), fixtures.admin().id()).update();

			registration.discardExpired();

			assertThat(jdbc.sql("select id from accounts where id in (?, ?, ?, ?, ?)")
					.params(expired.id(), verified.id(), recent.id(), linkStillValid.id(), warned.id())
					.query(Long.class).list())
					.containsExactlyInAnyOrder(verified.id(), recent.id(), linkStillValid.id(), warned.id());
		}

	}

	@Nested
	class ForgottenPassword {

		@Test
		void linkChangesPasswordOnceAndRevokesSessions() {
			Login account = fixtures.account("VOLUNTEER");
			String session = api.token(account);
			assertThat(requestLink(account.email().toUpperCase())).hasStatus(HttpStatus.ACCEPTED);
			SentEmail mail = awaitMail(account.email(), 1);
			assertThat(mail.subject()).isEqualTo("[VOSOR] Đặt lại mật khẩu");
			assertThat(tokenLifetime(account.email(), "PASSWORD_RESET")).isEqualTo(Duration.ofMinutes(30));
			String token = tokenIn(mail);

			assertThat(check(token)).hasStatus(HttpStatus.NO_CONTENT);
			assertProblem(reset(token, "yeu"), HttpStatus.BAD_REQUEST, "INVALID_PASSWORD");
			assertThat(reset(token, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

			assertThat(api.call(HttpMethod.GET, "/auth/me", session, null)).hasStatus(HttpStatus.UNAUTHORIZED);
			assertProblem(api.login(account.email(), AccountFixtures.PASSWORD), HttpStatus.UNAUTHORIZED,
					"INVALID_CREDENTIALS");
			assertThat(api.login(account.email(), NEW_PASSWORD)).hasStatusOk();
			assertProblem(check(token), HttpStatus.BAD_REQUEST, "INVALID_RESET_LINK");
			assertProblem(reset(token, AccountFixtures.PASSWORD), HttpStatus.BAD_REQUEST, "INVALID_RESET_LINK");
		}

		@Test
		void resetLiftsLoginLock() {
			Login account = fixtures.account("SPONSOR");
			for (int i = 0; i < 5; i++) {
				api.login(account.email(), "sai-mat-khau1");
			}
			assertProblem(api.login(account.email(), AccountFixtures.PASSWORD), HttpStatus.TOO_MANY_REQUESTS,
					"LOGIN_LOCKED");
			requestLink(account.email());

			reset(tokenIn(awaitMail(account.email(), 1)), NEW_PASSWORD);

			assertThat(api.login(account.email(), NEW_PASSWORD)).hasStatusOk();
		}

		@Test
		void newLinkInvalidatesOldOne() {
			Login account = fixtures.account("SPONSOR");
			requestLink(account.email());
			String oldToken = tokenIn(awaitMail(account.email(), 1));
			requestLink(account.email());
			String newToken = tokenIn(awaitMail(account.email(), 2));

			assertProblem(reset(oldToken, NEW_PASSWORD), HttpStatus.BAD_REQUEST, "INVALID_RESET_LINK");
			assertThat(reset(newToken, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
		}

		@Test
		void expiredLinkIsRejected() {
			Login account = fixtures.account("SPONSOR");
			requestLink(account.email());
			String token = tokenIn(awaitMail(account.email(), 1));
			jdbc.sql("update auth_tokens set expires_at = now() where account_id = ?").param(account.id()).update();

			assertProblem(check(token), HttpStatus.BAD_REQUEST, "INVALID_RESET_LINK");
			assertProblem(reset(token, NEW_PASSWORD), HttpStatus.BAD_REQUEST, "INVALID_RESET_LINK");
		}

		@Test
		void tokensOfOnePurposeDoNotWorkForTheOther() {
			Login account = fixtures.account("SPONSOR");
			requestLink(account.email());
			String resetToken = tokenIn(awaitMail(account.email(), 1));
			register(email, "SPONSOR", AccountFixtures.PASSWORD);
			String verificationToken = tokenIn(awaitMail(email, 1));

			assertProblem(verify(resetToken), HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_LINK");
			assertProblem(reset(verificationToken, NEW_PASSWORD), HttpStatus.BAD_REQUEST, "INVALID_RESET_LINK");
		}

		@Test
		void unknownEmailIsReported() {
			assertProblem(requestLink(email), HttpStatus.NOT_FOUND, "EMAIL_NOT_REGISTERED");
		}

		@Test
		void fourthRequestWithinAnHourIsLimited() {
			String registered = fixtures.account("SPONSOR").email();
			for (int i = 0; i < 3; i++) {
				assertThat(requestLink(registered)).hasStatus(HttpStatus.ACCEPTED);
			}

			assertProblem(requestLink(registered), HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED");
		}

	}

	private MvcTestResult register(String address, String type, String password) {
		return api.post("/auth/register", """
				{"accountType": "%s", "organizationName": " CLB Tình nguyện ", "email": "%s", "password": "%s"}
				""".formatted(type, address, password));
	}

	private MvcTestResult verify(String token) {
		return api.post("/auth/verify-email", "{\"token\": \"%s\"}".formatted(token));
	}

	private MvcTestResult resend(String address) {
		return api.post("/auth/resend-verification", "{\"email\": \"%s\"}".formatted(address));
	}

	private MvcTestResult requestLink(String address) {
		return api.post("/auth/forgot-password", "{\"email\": \"%s\"}".formatted(address));
	}

	private MvcTestResult check(String token) {
		return api.post("/auth/reset-password/check", "{\"token\": \"%s\"}".formatted(token));
	}

	private MvcTestResult reset(String token, String password) {
		return api.post("/auth/reset-password",
				"{\"token\": \"%s\", \"newPassword\": \"%s\"}".formatted(token, password));
	}

	private SentEmail awaitMail(String to, int count) {
		await().atMost(Duration.ofSeconds(10)).until(() -> mails.sentTo(to).size() == count);
		return mails.sentTo(to).getLast();
	}

	/** Thời hạn link được tính lại ngay sau khi gửi; chờ xong rồi mới sửa thời hạn trong test. */
	private void awaitDeliveryRecorded(String address) {
		await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
				select t.expires_at > t.created_at + interval '15 minutes'
				from auth_tokens t join accounts a on a.id = t.account_id
				where a.email = ? order by t.id desc limit 1
				""").param(address).query(Boolean.class).single());
	}

	private static String tokenIn(SentEmail mail) {
		Matcher matcher = LINK_TOKEN.matcher(mail.text());
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
	}

	private Duration tokenLifetime(String address, String purpose) {
		return Duration.ofSeconds(jdbc.sql("""
				select extract(epoch from t.expires_at - t.created_at)::bigint
				from auth_tokens t join accounts a on a.id = t.account_id
				where a.email = ? and t.purpose = cast(? as auth_token_purpose)
				""").params(address, purpose).query(Long.class).single());
	}

	private void expireRegistration(String address) {
		awaitDeliveryRecorded(address);
		jdbc.sql("""
				update auth_tokens set expires_at = now()
				where account_id = (select id from accounts where email = ?)
				""").param(address).update();
		registeredTwoDaysAgo(address);
	}

	private void registeredTwoDaysAgo(String address) {
		jdbc.sql("update accounts set created_at = now() - interval '2 days' where email = ?").param(address).update();
	}

}

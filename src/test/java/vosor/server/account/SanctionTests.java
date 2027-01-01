package vosor.server.account;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.application.SanctionService;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;

/** Cảnh cáo, chặn (UC37) và thu hồi Verified (UC63). */
@AccountApiTest
class SanctionTests {

	static final String WARNING = "{\"message\": \"Nội dung sai sự thật\", \"durationDays\": 7}";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEvents events;

	@Autowired
	SanctionService sanctions;

	ApiClient api;

	AccountFixtures fixtures;

	Login sponsor;

	String sponsorToken;

	Login admin;

	String adminToken;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		fixtures = new AccountFixtures(jdbc);
		sponsor = fixtures.account("SPONSOR");
		sponsorToken = api.token(sponsor);
		admin = fixtures.admin();
		adminToken = api.adminToken(admin);
	}

	@Test
	void warningIsPublicAndDoesNotRestrictFeatures() {
		MvcTestResult result = act("/warnings", WARNING);

		assertThat(result).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("WARNED"))
				.hasPathSatisfying("$.warnings[0].reason", v -> v.assertThat().isEqualTo("MANUAL"))
				.hasPathSatisfying("$.warnings[0].issuedBy.id", v -> v.assertThat().isEqualTo((int) admin.id()))
				.hasPathSatisfying("$.warnings[0].active", v -> v.assertThat().isEqualTo(true))
				.hasPathSatisfying("$.warnings[0].removable", v -> v.assertThat().isEqualTo(false));
		assertThat(api.call(HttpMethod.GET, "/organizations/" + sponsor.id(), null, null)).bodyJson()
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("WARNED"))
				.hasPathSatisfying("$.warnings[0].message", v -> v.assertThat().isEqualTo("Nội dung sai sự thật"));
		assertThat(api.call(HttpMethod.POST, "/me/verification-requests", sponsorToken, "{}"))
				.hasStatus(HttpStatus.CREATED);
		assertThat(events.stream(AccountWarnedEvent.class)).containsExactly(
				new AccountWarnedEvent(id(result, "$.warnings[0].id"), sponsor.id(), WarningReason.MANUAL, null,
						"Nội dung sai sự thật"));
	}

	@Test
	void warningNeedsMessageAndAtLeastSevenDays() {
		assertProblem(act("/warnings", "{\"message\": \" \", \"durationDays\": 7}"), HttpStatus.BAD_REQUEST,
				"VALIDATION_FAILED");
		assertProblem(act("/warnings", "{\"message\": \"Lý do\"}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertProblem(act("/warnings", "{\"message\": \"Lý do\", \"durationDays\": 6}"), HttpStatus.BAD_REQUEST,
				"VALIDATION_FAILED");
		assertProblem(act("/warnings", "{\"message\": \"Lý do\", \"durationDays\": 366}"),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(status()).isEqualTo("NORMAL");
		assertThat(act("/warnings", "{\"message\": \"Lý do\", \"durationDays\": 365}")).hasStatusOk();
	}

	@Test
	void warningIsRemovedOnlyAfterSevenDays() {
		long recent = id(act("/warnings", WARNING), "$.warnings[0].id");
		assertProblem(act("/warnings/" + recent + "/remove", null), HttpStatus.CONFLICT, "WARNING_NOT_REMOVABLE");
		long old = insertWarning("8 days", "30 days");

		assertThat(act("/warnings/" + old + "/remove", null)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("WARNED"));
		assertProblem(act("/warnings/" + old + "/remove", null), HttpStatus.CONFLICT, "WARNING_NOT_REMOVABLE");
		age(recent, "7 days 1 minute", "30 days");
		assertThat(act("/warnings/" + recent + "/remove", null)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("NORMAL"));

		assertThat(jdbc.sql("select count(*) from warnings where account_id = ? and removed_by = ?")
				.params(sponsor.id(), admin.id()).query(Long.class).single()).isEqualTo(2);
		assertThat(events.stream(WarningRemovedEvent.class)).containsExactly(
				new WarningRemovedEvent(old, sponsor.id()), new WarningRemovedEvent(recent, sponsor.id()));
		// Cảnh cáo của tổ chức khác
		assertProblem(api.call(HttpMethod.POST, "/admin/organizations/" + fixtures.account("SPONSOR").id()
				+ "/warnings/" + recent + "/remove", adminToken, null), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void statusReturnsToNormalWhenEveryWarningExpires() {
		long first = id(act("/warnings", WARNING), "$.warnings[0].id");
		long second = id(act("/warnings", WARNING), "$.warnings[0].id");
		Login blocked = fixtures.account("VOLUNTEER");
		fixtures.setStatus(blocked.id(), "BLOCKED");

		age(first, "8 days", "-1 minutes");
		sanctions.clearExpiredWarnings();
		assertThat(status()).isEqualTo("WARNED");

		age(second, "8 days", "-1 minutes");
		sanctions.clearExpiredWarnings();
		assertThat(status()).isEqualTo("NORMAL");
		assertThat(status(blocked)).isEqualTo("BLOCKED");
	}

	@Test
	void blockedOrganizationOnlyHasGuestRights() {
		assertProblem(act("/block", "{\"reason\": \" \"}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		MvcTestResult result = act("/block", "{\"reason\": \"Lừa đảo\"}");

		assertThat(result).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("BLOCKED"))
				.hasPathSatisfying("$.blocks[0].reason", v -> v.assertThat().isEqualTo("Lừa đảo"))
				.hasPathSatisfying("$.blocks[0].blockedBy.id", v -> v.assertThat().isEqualTo((int) admin.id()));
		// Phiên đã mở mất quyền ngay ở request kế tiếp, nhưng vẫn đăng nhập được
		assertProblem(api.call(HttpMethod.POST, "/me/verification-requests", sponsorToken, "{}"),
				HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
		assertThat(api.call(HttpMethod.GET, "/auth/me", sponsorToken, null)).hasStatusOk();
		assertThat(events.stream(AccountBlockedEvent.class))
				.containsExactly(new AccountBlockedEvent(id(result, "$.blocks[0].id"), sponsor.id(), "Lừa đảo"));
	}

	@Test
	void concurrentBlocksCreateOneRecord() {
		List<Integer> statuses = Stream.generate(() -> CompletableFuture.supplyAsync(
				() -> act("/block", "{\"reason\": \"Lừa đảo\"}").getResponse().getStatus())).limit(4).toList().stream()
				.map(CompletableFuture::join).toList();

		assertThat(statuses).containsExactlyInAnyOrder(200, 409, 409, 409);
		assertProblem(act("/block", "{\"reason\": \"Lừa đảo\"}"), HttpStatus.CONFLICT, "ALREADY_BLOCKED");
	}

	@Test
	void unblockingRestoresStatusFromActiveWarnings() {
		assertProblem(act("/unblock", null), HttpStatus.CONFLICT, "NOT_BLOCKED");
		act("/block", "{\"reason\": \"Lừa đảo\"}");
		// Cảnh cáo khi đang bị chặn không được làm tổ chức hết bị chặn
		assertThat(act("/warnings", WARNING)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("BLOCKED"));

		assertThat(act("/unblock", null)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("WARNED"))
				.hasPathSatisfying("$.blocks[0].unblockedBy.id", v -> v.assertThat().isEqualTo((int) admin.id()));

		jdbc.sql("delete from warnings where account_id = ?").param(sponsor.id()).update();
		act("/block", "{\"reason\": \"Lần hai\"}");
		assertThat(act("/unblock", null)).bodyJson()
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("NORMAL"))
				.hasPathSatisfying("$.blocks.length()", v -> v.assertThat().isEqualTo(2));
		assertThat(events.stream(AccountUnblockedEvent.class)).hasSize(2);
	}

	@Test
	void revokingVerificationAlsoWarns() {
		assertProblem(act("/revoke-verification", WARNING), HttpStatus.CONFLICT, "NOT_VERIFIED");
		fixtures.setVerified(sponsor.id(), true);
		assertProblem(act("/revoke-verification", "{\"message\": \"Lý do\", \"durationDays\": 1}"),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		MvcTestResult result = act("/revoke-verification", WARNING);

		assertThat(result).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.organization.verified", v -> v.assertThat().isEqualTo(false))
				.hasPathSatisfying("$.organization.status", v -> v.assertThat().isEqualTo("WARNED"));
		long warningId = id(result, "$.warnings[0].id");
		assertThat(jdbc.sql("""
				select count(*) from verification_revocations where account_id = ? and admin_id = ? and warning_id = ?
				""").params(sponsor.id(), admin.id(), warningId).query(Long.class).single()).isOne();
		assertThat(events.stream(AccountWarnedEvent.class)).containsExactly(
				new AccountWarnedEvent(warningId, sponsor.id(), WarningReason.VERIFICATION_REVOKED, null,
						"Nội dung sai sự thật"));
		assertThat(api.call(HttpMethod.POST, "/me/verification-requests", sponsorToken, "{}"))
				.hasStatus(HttpStatus.CREATED);
	}

	@Test
	void adminSearchesOrganizations() {
		Login unverified = fixtures.unverifiedAccount("SPONSOR");
		jdbc.sql("update sponsor_portfolios set company_name = 'Công ty 100% Đậu Phộng' where account_id = ?")
				.param(sponsor.id()).update();

		assertThat(search("keyword=100% dau phong")).containsExactly(sponsor.id());
		assertThat(search("keyword=" + sponsor.email() + "&organizationType=SPONSOR&status=NORMAL&verified=false"))
				.containsExactly(sponsor.id());
		assertThat(search("keyword=" + sponsor.email() + "&organizationType=VOLUNTEER")).isEmpty();
		assertThat(search("keyword=" + sponsor.email() + "&status=BLOCKED")).isEmpty();
		assertThat(search("keyword=" + unverified.email())).isEmpty();
		assertProblem(api.call(HttpMethod.GET, "/admin/organizations?sort=passwordHash", adminToken, null),
				HttpStatus.BAD_REQUEST, "BAD_REQUEST");
		assertProblem(api.call(HttpMethod.GET, "/admin/organizations/" + unverified.id(), adminToken, null),
				HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(api.call(HttpMethod.POST, "/admin/organizations/" + unverified.id() + "/warnings", adminToken,
				WARNING), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void onlyAdminsCanSanction() {
		String path = "/admin/organizations/" + sponsor.id();
		assertProblem(api.call(HttpMethod.GET, path, sponsorToken, null), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, path + "/block", sponsorToken, "{\"reason\": \"x\"}"),
				HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, path + "/block", null, "{\"reason\": \"x\"}"),
				HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
	}

	private MvcTestResult act(String action, String json) {
		return api.call(HttpMethod.POST, "/admin/organizations/" + sponsor.id() + action, adminToken, json);
	}

	private List<Long> search(String query) {
		MvcTestResult result = api.call(HttpMethod.GET, "/admin/organizations?" + query, adminToken, null);
		assertThat(result).hasStatusOk();
		return ApiClient.<List<Number>>read(result, "$.content[*].accountId").stream().map(Number::longValue).toList();
	}

	private long insertWarning(String startedAgo, String expiresIn) {
		return jdbc.sql("""
				insert into warnings (account_id, admin_id, message, started_at, expires_at)
				values (?, ?, 'Cảnh cáo cũ', now() - cast(? as interval), now() + cast(? as interval)) returning id
				""").params(sponsor.id(), admin.id(), startedAgo, expiresIn).query(Long.class).single();
	}

	private void age(long warningId, String startedAgo, String expiresIn) {
		jdbc.sql("""
				update warnings set started_at = now() - cast(? as interval), expires_at = now() + cast(? as interval)
				where id = ?
				""").params(startedAgo, expiresIn, warningId).update();
	}

	private String status() {
		return status(sponsor);
	}

	private String status(Login account) {
		return jdbc.sql("select status from accounts where id = ?").param(account.id()).query(String.class).single();
	}

	private static long id(MvcTestResult result, String path) {
		return ApiClient.<Number>read(result, path).longValue();
	}

}

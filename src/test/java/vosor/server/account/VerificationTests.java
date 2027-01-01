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

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;

/** Gửi (UC05) và duyệt (UC39) yêu cầu xác minh. */
@AccountApiTest
class VerificationTests {

	static final String MINE = "/me/verification-requests";

	static final String ADMIN = "/admin/verification-requests";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEvents events;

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
	void acceptingGivesVerifiedBadgeAndPublishesEvent() {
		assertThat(api.call(HttpMethod.GET, MINE + "/latest", sponsorToken, null)).hasStatus(HttpStatus.NO_CONTENT);
		int id = submit();

		MvcTestResult result = accept(id);

		assertThat(result).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("ACCEPTED"))
				.hasPathSatisfying("$.reviewedAt", v -> v.assertThat().isNotNull());
		assertThat(jdbc.sql("""
				select count(*) from accounts a join verification_requests r on r.account_id = a.id
				where r.id = ? and r.reviewed_by = ? and a.is_verified and a.verified_at is not null
				""").params(id, admin.id()).query(Long.class).single()).isOne();
		assertThat(api.call(HttpMethod.GET, "/organizations/" + sponsor.id(), null, null)).bodyJson()
				.hasPathSatisfying("$.verified", v -> v.assertThat().isEqualTo(true));
		assertThat(events.stream(VerificationReviewedEvent.class))
				.containsExactly(new VerificationReviewedEvent(id, sponsor.id(), VerificationStatus.ACCEPTED, null));
		assertProblem(submitRaw(), HttpStatus.CONFLICT, "ALREADY_VERIFIED");
	}

	@Test
	void denyingRequiresReasonAndAllowsResubmitting() {
		int id = submit();
		assertProblem(deny(id, "  "), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");

		assertThat(deny(id, "Thiếu giấy tờ")).hasStatusOk();

		assertThat(api.call(HttpMethod.GET, MINE + "/latest", sponsorToken, null)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("DENIED"))
				.hasPathSatisfying("$.denyReason", v -> v.assertThat().isEqualTo("Thiếu giấy tờ"));
		assertThat(events.stream(VerificationReviewedEvent.class))
				.containsExactly(new VerificationReviewedEvent(id, sponsor.id(), VerificationStatus.DENIED,
						"Thiếu giấy tờ"));
		assertThat(jdbc.sql("select is_verified from accounts where id = ?").param(sponsor.id()).query(Boolean.class)
				.single()).isFalse();
		assertThat(submitRaw()).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void onlyOnePendingRequestAtATime() {
		List<Integer> statuses = Stream.generate(() -> CompletableFuture.supplyAsync(
				() -> submitRaw().getResponse().getStatus())).limit(4).toList().stream()
				.map(CompletableFuture::join).toList();

		assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409);
		assertProblem(submitRaw(), HttpStatus.CONFLICT, "VERIFICATION_PENDING");
	}

	@Test
	void requestIsReviewedOnlyOnce() {
		int id = submit();
		List<Integer> statuses = Stream.of(CompletableFuture.supplyAsync(() -> accept(id)),
				CompletableFuture.supplyAsync(() -> deny(id, "Lý do"))).toList().stream()
				.map(call -> call.join().getResponse().getStatus()).toList();

		assertThat(statuses).containsExactlyInAnyOrder(200, 409);
		assertProblem(accept(id), HttpStatus.CONFLICT, "VERIFICATION_ALREADY_REVIEWED");
		assertProblem(accept(999_999), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void adminListsPendingRequestsOldestFirst() {
		int first = submit();
		int denied = submitAs(fixtures.account("VOLUNTEER"));
		deny(denied, "Lý do");
		int second = submitAs(fixtures.account("VOLUNTEER"));

		MvcTestResult result = api.call(HttpMethod.GET, ADMIN + "?size=100", adminToken, null);

		assertThat(ApiClient.<List<Integer>>read(result, "$.content[*].id")).containsSubsequence(first, second)
				.doesNotContain(denied);
		assertThat(api.call(HttpMethod.GET, ADMIN + "/" + first, adminToken, null)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.email", v -> v.assertThat().isEqualTo(sponsor.email()))
				.hasPathSatisfying("$.message", v -> v.assertThat().isEqualTo("Xin xác minh"));
	}

	@Test
	void rolesAreEnforced() {
		int id = submit();
		assertProblem(api.call(HttpMethod.POST, ADMIN + "/" + id + "/accept", sponsorToken, null),
				HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, MINE, adminToken, "{}"), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, MINE, null, "{}"), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		fixtures.setStatus(sponsor.id(), "BLOCKED");
		assertProblem(submitRaw(), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
	}

	private MvcTestResult submitRaw() {
		return api.call(HttpMethod.POST, MINE, sponsorToken, "{\"message\": \"Xin xác minh\"}");
	}

	private int submit() {
		return read(submitRaw(), "$.id");
	}

	private int submitAs(Login account) {
		return read(api.call(HttpMethod.POST, MINE, api.token(account), "{}"), "$.id");
	}

	private MvcTestResult accept(int id) {
		return api.call(HttpMethod.POST, ADMIN + "/" + id + "/accept", adminToken, null);
	}

	private MvcTestResult deny(int id, String reason) {
		return api.call(HttpMethod.POST, ADMIN + "/" + id + "/deny", adminToken,
				"{\"reason\": \"%s\"}".formatted(reason));
	}

}

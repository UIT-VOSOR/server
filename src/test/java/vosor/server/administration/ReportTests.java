package vosor.server.administration;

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

import vosor.server.account.AccountApiTest;
import vosor.server.account.AccountFixtures;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.ApiClient;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;

/** Báo cáo vi phạm (UC43) và xử lý báo cáo (UC44), phần portfolio và bài đăng. */
@AccountApiTest
class ReportTests {

	static final String WARNING = "{\"message\": \"Vi phạm\", \"durationDays\": 7}";

	static final String WARN = "{\"actions\": [\"WARN\"], \"warning\": " + WARNING + "}";

	static final String BLOCK = "{\"actions\": [\"BLOCK\"], \"blockReason\": \"Lừa đảo\"}";

	static final String DELETE_POST = "{\"actions\": [\"DELETE_POST\", \"WARN\"], \"warning\": " + WARNING
			+ ", \"note\": \"Đã kiểm tra\"}";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEvents events;

	ApiClient api;

	AccountFixtures accounts;

	Login reporter;

	String reporterToken;

	Login reported;

	String reportedToken;

	Login admin;

	String adminToken;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		reporter = accounts.account("SPONSOR");
		reporterToken = api.token(reporter);
		reported = accounts.account("VOLUNTEER");
		reportedToken = api.token(reported);
		admin = accounts.admin();
		adminToken = api.adminToken(admin);
	}

	@Test
	void reportWaitsInAdminQueue() {
		long post = post("PUBLIC");
		long first = submit("PORTFOLIO", reported.id());
		long second = submit("POST", post);

		MvcTestResult queue = api.call(HttpMethod.GET, "/admin/reports?status=PENDING&size=100", adminToken, null);
		assertThat(ApiClient.<List<Number>>read(queue, "$.content[*].id").stream().map(Number::longValue))
				.containsSubsequence(first, second);
		MvcTestResult posts = api.call(HttpMethod.GET, "/admin/reports?targetType=POST&size=100", adminToken, null);
		assertThat(ApiClient.<List<Number>>read(posts, "$.content[*].id").stream().map(Number::longValue))
				.contains(second).doesNotContain(first);
		assertThat(api.call(HttpMethod.GET, "/admin/reports/" + second, adminToken, null)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.targetId", v -> v.assertThat().isEqualTo((int) post))
				.hasPathSatisfying("$.postCaption", v -> v.assertThat().isEqualTo("Bài đăng"))
				.hasPathSatisfying("$.reported.accountId", v -> v.assertThat().isEqualTo((int) reported.id()))
				.hasPathSatisfying("$.reporter.accountId", v -> v.assertThat().isEqualTo((int) reporter.id()))
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("PENDING"));
	}

	@Test
	void reportIsValidated() {
		assertProblem(submitRaw("PORTFOLIO", reported.id(), " "), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertProblem(submitRaw("PORTFOLIO", reporter.id(), "Lý do"), HttpStatus.BAD_REQUEST, "CANNOT_REPORT_SELF");
		assertProblem(submitRaw("PORTFOLIO", accounts.unverifiedAccount("VOLUNTEER").id(), "Lý do"),
				HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(submitRaw("POST", post("ONLY_ME"), "Lý do"), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(api.call(HttpMethod.POST, "/reports", reportedToken, json("POST", post("PUBLIC"), "Lý do")),
				HttpStatus.BAD_REQUEST, "CANNOT_REPORT_SELF");
		assertThat(submitRaw("NEGOTIATE_DEADLOCK", 1, "Lý do")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void sameTargetHasOnePendingReportPerReporter() {
		List<Integer> statuses = Stream.generate(() -> CompletableFuture.supplyAsync(
				() -> submitRaw("PORTFOLIO", reported.id(), "Lý do").getResponse().getStatus())).limit(4).toList()
				.stream().map(CompletableFuture::join).toList();
		assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409);
		assertProblem(submitRaw("PORTFOLIO", reported.id(), "Lý do"), HttpStatus.CONFLICT, "REPORT_PENDING");

		String other = api.token(accounts.account("SPONSOR"));
		assertThat(api.call(HttpMethod.POST, "/reports", other, json("PORTFOLIO", reported.id(), "Lý do")))
				.hasStatus(HttpStatus.CREATED);
		long id = jdbc.sql("select id from violation_reports where reporter_account_id = ?").param(reporter.id())
				.query(Long.class).single();
		assertThat(dismiss(id)).hasStatusOk();
		submit("PORTFOLIO", reported.id());
	}

	@Test
	void portfolioReportIsResolvedByWarning() {
		long id = submit("PORTFOLIO", reported.id());

		assertThat(resolve(id, WARN)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("RESOLVED"))
				.hasPathSatisfying("$.actions", v -> v.assertThat().asArray().containsExactly("WARN"))
				.hasPathSatisfying("$.handledBy", v -> v.assertThat().isEqualTo((int) admin.id()))
				.hasPathSatisfying("$.handledAt", v -> v.assertThat().isNotNull())
				.hasPathSatisfying("$.reported.status", v -> v.assertThat().isEqualTo("WARNED"));

		assertThat(jdbc.sql("""
				select count(*) from warnings
				where account_id = ? and reason = 'VIOLATION_REPORT' and violation_report_id = ?
				""").params(reported.id(), id).query(Long.class).single()).isOne();
		assertThat(events.stream(ReportHandledEvent.class))
				.containsExactly(new ReportHandledEvent(id, reporter.id(), ReportStatus.RESOLVED));
	}

	@Test
	void portfolioReportIsResolvedByBlocking() {
		long id = submit("PORTFOLIO", reported.id());

		assertThat(resolve(id, BLOCK)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.reported.status", v -> v.assertThat().isEqualTo("BLOCKED"));

		assertThat(jdbc.sql("select violation_report_id from account_blocks where account_id = ?")
				.param(reported.id()).query(Long.class).single()).isEqualTo(id);
		long again = submit("PORTFOLIO", reported.id());
		assertProblem(resolve(again, BLOCK), HttpStatus.CONFLICT, "ALREADY_BLOCKED");
		assertThat(status(again)).isEqualTo("PENDING");
	}

	@Test
	void postReportDeletesPostAndWarnsAuthor() {
		long post = post("PUBLIC");
		long id = submit("POST", post);

		assertThat(resolve(id, DELETE_POST)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.targetDeleted", v -> v.assertThat().isEqualTo(true))
				.hasPathSatisfying("$.adminNote", v -> v.assertThat().isEqualTo("Đã kiểm tra"));

		assertThat(jdbc.sql("select action from report_actions where violation_report_id = ?").param(id)
				.query(String.class).list()).containsExactlyInAnyOrder("DELETE_POST", "WARN");
		assertThat(jdbc.sql("select count(*) from warnings where account_id = ? and post_id = ?")
				.params(reported.id(), post).query(Long.class).single()).isOne();
	}

	@Test
	void authorOfAlreadyDeletedPostCanStillBeWarned() {
		long post = post("PUBLIC");
		long id = submit("POST", post);
		assertProblem(resolve(id, WARN), HttpStatus.BAD_REQUEST, "INVALID_REPORT_ACTIONS");
		api.call(HttpMethod.DELETE, "/posts/" + post, reportedToken, null);

		assertProblem(resolve(id, DELETE_POST), HttpStatus.BAD_REQUEST, "INVALID_REPORT_ACTIONS");
		assertThat(resolve(id, WARN)).hasStatusOk();

		assertThat(jdbc.sql("select reason from warnings where account_id = ?").param(reported.id())
				.query(String.class).single()).isEqualTo("VIOLATION_REPORT");
	}

	@Test
	void actionsMustMatchTargetAndCarryTheirDetails() {
		long id = submit("PORTFOLIO", reported.id());

		for (String json : List.of(DELETE_POST, "{\"actions\": [\"WARN\"]}", "{\"actions\": [\"BLOCK\"]}",
				"{\"actions\": [\"WARN\", \"BLOCK\"], \"blockReason\": \"x\", \"warning\": " + WARNING + "}",
				"{\"actions\": [\"WARN\"], \"blockReason\": \"x\", \"warning\": " + WARNING + "}")) {
			assertProblem(resolve(id, json), HttpStatus.BAD_REQUEST, "INVALID_REPORT_ACTIONS");
		}
		assertProblem(resolve(id, "{\"actions\": []}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertProblem(resolve(id, "{\"actions\": [\"WARN\"], \"warning\": {\"message\": \"x\", \"durationDays\": 6}}"),
				HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(status(id)).isEqualTo("PENDING");
	}

	@Test
	void reportIsHandledOnlyOnce() {
		long id = submit("PORTFOLIO", reported.id());

		List<Integer> statuses = Stream.of(CompletableFuture.supplyAsync(() -> resolve(id, WARN)),
				CompletableFuture.supplyAsync(() -> dismiss(id))).toList().stream()
				.map(call -> call.join().getResponse().getStatus()).toList();

		assertThat(statuses).containsExactlyInAnyOrder(200, 409);
		assertProblem(dismiss(id), HttpStatus.CONFLICT, "REPORT_ALREADY_HANDLED");
		assertProblem(dismiss(999_999), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void dismissedReportIsAnnouncedWithoutSanction() {
		long id = submit("PORTFOLIO", reported.id());

		assertThat(dismiss(id)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("DISMISSED"))
				.hasPathSatisfying("$.adminNote", v -> v.assertThat().isEqualTo("Không vi phạm"))
				.hasPathSatisfying("$.reported.status", v -> v.assertThat().isEqualTo("NORMAL"));

		assertThat(events.stream(ReportHandledEvent.class))
				.containsExactly(new ReportHandledEvent(id, reporter.id(), ReportStatus.DISMISSED));
	}

	@Test
	void rolesAreEnforced() {
		long id = submit("PORTFOLIO", reported.id());

		assertProblem(api.call(HttpMethod.GET, "/admin/reports", reporterToken, null), HttpStatus.FORBIDDEN,
				"FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, "/admin/reports/" + id + "/dismiss", reportedToken, "{}"),
				HttpStatus.FORBIDDEN, "FORBIDDEN");
		String json = json("PORTFOLIO", reported.id(), "Lý do");
		assertProblem(api.call(HttpMethod.POST, "/reports", adminToken, json), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, "/reports", null, json), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		accounts.setStatus(reporter.id(), "BLOCKED");
		assertProblem(submitRaw("PORTFOLIO", reported.id(), "Lý do"), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
	}

	private long post(String visibility) {
		return jdbc.sql("""
				insert into posts (author_account_id, caption, visibility)
				values (?, 'Bài đăng', cast(? as visibility)) returning id
				""").params(reported.id(), visibility).query(Long.class).single();
	}

	private long submit(String targetType, long targetId) {
		MvcTestResult result = submitRaw(targetType, targetId, "Nội dung lừa đảo");
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return ApiClient.<Number>read(result, "$.id").longValue();
	}

	private MvcTestResult submitRaw(String targetType, long targetId, String reason) {
		return api.call(HttpMethod.POST, "/reports", reporterToken, json(targetType, targetId, reason));
	}

	private MvcTestResult resolve(long id, String json) {
		return api.call(HttpMethod.POST, "/admin/reports/" + id + "/resolve", adminToken, json);
	}

	private MvcTestResult dismiss(long id) {
		return api.call(HttpMethod.POST, "/admin/reports/" + id + "/dismiss", adminToken,
				"{\"note\": \"Không vi phạm\"}");
	}

	private String status(long id) {
		return jdbc.sql("select status from violation_reports where id = ?").param(id).query(String.class).single();
	}

	private static String json(String targetType, long targetId, String reason) {
		return "{\"targetType\": \"%s\", \"targetId\": %d, \"reason\": \"%s\"}".formatted(targetType, targetId,
				reason);
	}

}

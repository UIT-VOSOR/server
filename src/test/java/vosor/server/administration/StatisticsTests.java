package vosor.server.administration;

import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountApiTest;
import vosor.server.account.AccountFixtures;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.ApiClient;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;

/**
 * Thống kê (UC40). CSDL dùng chung với các lớp test khác nên số hiện tại so theo phần tăng thêm; số phát sinh kiểm tra ở
 * các ngày trong quá khứ mà không test nào khác dùng.
 */
@AccountApiTest
class StatisticsTests {

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	ApiClient api;

	AccountFixtures accounts;

	String adminToken;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		adminToken = api.adminToken(accounts.admin());
	}

	@Test
	void overviewShowsCurrentNumbers() {
		MvcTestResult before = statistics("");

		Login volunteer = accounts.account("VOLUNTEER");
		Login warned = accounts.account("SPONSOR");
		Login blocked = accounts.account("SPONSOR");
		accounts.unverifiedAccount("SPONSOR");
		accounts.setStatus(warned.id(), "WARNED");
		accounts.setStatus(blocked.id(), "BLOCKED");
		jdbc.sql("insert into verification_requests (account_id) values (?)").param(warned.id()).update();
		jdbc.sql("""
				insert into violation_reports (reporter_account_id, target_type, target_account_id, reason)
				values (?, 'PORTFOLIO', ?, 'Lý do')
				""").params(volunteer.id(), warned.id()).update();
		proposal(volunteer, "OPEN");
		proposal(volunteer, "CLOSED");
		jdbc.sql("""
				insert into packages (sponsor_portfolio_id, name, type)
				select id, 'Gói', 'IN_KIND' from sponsor_portfolios where account_id = ?
				""").param(warned.id()).update();

		MvcTestResult after = statistics("");
		assertIncrease(before, after, "volunteers", 1);
		assertIncrease(before, after, "sponsors", 2);
		assertIncrease(before, after, "warnedOrganizations", 1);
		assertIncrease(before, after, "blockedOrganizations", 1);
		assertIncrease(before, after, "pendingVerificationRequests", 1);
		assertIncrease(before, after, "pendingReports", 1);
		assertIncrease(before, after, "openProposals", 1);
		assertIncrease(before, after, "openPackages", 1);
	}

	@Test
	void activityCountsRecordsCreatedInRangeByVietnamTime() {
		Login volunteer = accounts.account("VOLUNTEER");
		Login sponsor = accounts.account("SPONSOR");
		Login unverified = accounts.unverifiedAccount("SPONSOR");
		// 10/03/2021 theo GMT+7 là từ 09/03 17:00Z tới 10/03 17:00Z
		createdAt("accounts", volunteer.id(), "2021-03-09 17:00Z");
		createdAt("accounts", sponsor.id(), "2021-03-10 17:00Z");
		createdAt("accounts", unverified.id(), "2021-03-10 05:00Z");
		long inside = post(volunteer, "2021-03-10 16:59Z", false);
		post(volunteer, "2021-03-10 05:00Z", true);
		post(volunteer, "2021-03-09 16:59Z", false);
		long proposal = proposal(volunteer, "OPEN");
		request("APPLY", proposal, sponsor, inside, "2021-03-10 05:00Z");
		request("INTEREST", proposal, sponsor, inside, "2021-03-11 05:00Z");

		assertActivity("from=2021-03-10&to=2021-03-10", 1, 0, 1, 1, 0);
		assertActivity("from=2021-03-09&to=2021-03-11", 1, 1, 2, 1, 1);
		assertActivity("from=2021-04-01&to=2021-04-30", 0, 0, 0, 0, 0);
	}

	@Test
	void defaultsToLastThirtyDays() {
		LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

		assertThat(statistics("")).bodyJson()
				.hasPathSatisfying("$.from", v -> v.assertThat().isEqualTo(today.minusDays(29).toString()))
				.hasPathSatisfying("$.to", v -> v.assertThat().isEqualTo(today.toString()));
		assertThat(statistics("?to=2022-01-31")).bodyJson()
				.hasPathSatisfying("$.from", v -> v.assertThat().isEqualTo("2022-01-02"));
	}

	@Test
	void rejectsInvalidRangeAndOtherRoles() {
		LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);
		for (String query : new String[] { "?from=2022-02-01&to=2022-01-31", "?to=" + tomorrow, "?from=1000-01-01" }) {
			assertProblem(call(query, adminToken), HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE");
		}
		assertThat(call("?from=hom-nay", adminToken)).hasStatus(HttpStatus.BAD_REQUEST);
		assertProblem(call("", api.token(accounts.account("SPONSOR"))), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(call("", null), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
	}

	private void assertActivity(String query, int volunteers, int sponsors, int posts, int applies, int interests) {
		assertThat(statistics("?" + query)).bodyJson()
				.hasPathSatisfying("$.activity.newVolunteers", v -> v.assertThat().isEqualTo(volunteers))
				.hasPathSatisfying("$.activity.newSponsors", v -> v.assertThat().isEqualTo(sponsors))
				.hasPathSatisfying("$.activity.posts", v -> v.assertThat().isEqualTo(posts))
				.hasPathSatisfying("$.activity.applyRequests", v -> v.assertThat().isEqualTo(applies))
				.hasPathSatisfying("$.activity.interestRequests", v -> v.assertThat().isEqualTo(interests));
	}

	private static void assertIncrease(MvcTestResult before, MvcTestResult after, String field, int expected) {
		int previous = ApiClient.read(before, "$.overview." + field);
		int current = ApiClient.read(after, "$.overview." + field);
		assertThat(current - previous).as(field).isEqualTo(expected);
	}

	private MvcTestResult statistics(String query) {
		MvcTestResult result = call(query, adminToken);
		assertThat(result).hasStatusOk();
		return result;
	}

	private MvcTestResult call(String query, String token) {
		return api.call(HttpMethod.GET, "/admin/statistics" + query, token, null);
	}

	private long proposal(Login volunteer, String status) {
		return jdbc.sql("""
				insert into proposals (volunteer_portfolio_id, name, start_date, status)
				select id, 'Chương trình', date '2027-03-01', cast(? as open_status)
				from volunteer_portfolios where account_id = ? returning id
				""").params(status, volunteer.id()).query(Long.class).single();
	}

	private long post(Login author, String createdAt, boolean deleted) {
		return jdbc.sql("""
				insert into posts (author_account_id, caption, created_at, deleted_at)
				values (?, 'Bài đăng', cast(? as timestamptz), case when ? then now() end) returning id
				""").params(author.id(), createdAt, deleted).query(Long.class).single();
	}

	private void request(String direction, long proposalId, Login sponsor, long postId, String createdAt) {
		jdbc.sql("""
				insert into connection_requests (direction, proposal_id, sponsor_portfolio_id, source_type,
				                                 source_post_id, created_at)
				select cast(? as request_direction), ?, id, 'POST', ?, cast(? as timestamptz)
				from sponsor_portfolios where account_id = ?
				""").params(direction, proposalId, postId, createdAt, sponsor.id()).update();
	}

	private void createdAt(String table, long id, String value) {
		jdbc.sql("update " + table + " set created_at = cast(? as timestamptz) where id = ?").params(value, id)
				.update();
	}

}

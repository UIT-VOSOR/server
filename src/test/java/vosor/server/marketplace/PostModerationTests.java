package vosor.server.marketplace;

import java.util.List;
import java.util.UUID;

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
import vosor.server.account.AccountWarnedEvent;
import vosor.server.account.ApiClient;
import vosor.server.account.WarningReason;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.marketplace.MarketplaceFixtures.ids;
import static vosor.server.marketplace.MarketplaceFixtures.postJson;

/** Quản trị viên rà soát, xóa bài đăng (UC38 – phần bài đăng) và hệ quả của việc chặn lên bài đăng (BR03). */
@AccountApiTest
class PostModerationTests {

	static final String WARNING = "{\"message\": \"Bài vi phạm\", \"durationDays\": 14}";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEvents events;

	ApiClient api;

	MarketplaceFixtures market;

	Login volunteer;

	String volunteerToken;

	Login sponsor;

	String sponsorToken;

	Login admin;

	String adminToken;

	long proposal;

	String tag;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		AccountFixtures accounts = new AccountFixtures(jdbc);
		market = new MarketplaceFixtures(jdbc, api);
		volunteer = accounts.account("VOLUNTEER");
		volunteerToken = api.token(volunteer);
		sponsor = accounts.account("SPONSOR");
		sponsorToken = api.token(sponsor);
		admin = accounts.admin();
		adminToken = api.adminToken(admin);
		proposal = market.proposal(volunteer, "Mùa hè xanh");
		tag = UUID.randomUUID().toString();
	}

	@Test
	void adminReviewsEveryPostWhateverItsVisibility() {
		long open = publish("PUBLIC");
		long hidden = publish("ONLY_ME");
		long removed = publish("PUBLIC");
		api.call(HttpMethod.DELETE, "/posts/" + removed, volunteerToken, null);
		block();

		assertThat(search("keyword=" + tag)).containsExactly(hidden, open);
		assertThat(search("keyword=" + tag + "&sort=createdAt,asc")).containsExactly(open, hidden);
		assertThat(search("keyword=" + tag + "&visibility=ONLY_ME")).containsExactly(hidden);
		assertThat(search("authorAccountId=" + volunteer.id() + "&size=1&page=1")).containsExactly(open);
		assertThat(search("authorAccountId=" + sponsor.id())).isEmpty();
		assertThat(api.call(HttpMethod.GET, "/admin/posts/" + hidden, adminToken, null)).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.author.status", v -> v.assertThat().isEqualTo("BLOCKED"))
				.hasPathSatisfying("$.proposal.name", v -> v.assertThat().isEqualTo("Mùa hè xanh"));
		assertProblem(api.call(HttpMethod.GET, "/admin/posts/" + removed, adminToken, null), HttpStatus.NOT_FOUND,
				"NOT_FOUND");
	}

	@Test
	void deletingWarnsAuthorAndKeepsRequests() {
		long post = publish("PUBLIC");
		long cash = market.cashPackage(sponsor, "Gói vàng", 1_000_000);
		assertThat(market.interest(sponsorToken, "/posts/" + post, cash)).hasStatus(HttpStatus.CREATED);
		assertProblem(delete(post, "{\"message\": \"Bài vi phạm\", \"durationDays\": 3}"), HttpStatus.BAD_REQUEST,
				"VALIDATION_FAILED");

		assertThat(delete(post, WARNING)).hasStatus(HttpStatus.NO_CONTENT);

		assertProblem(api.call(HttpMethod.GET, "/posts/" + post, null, null), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertThat(jdbc.sql("select deleted_by_admin from posts where id = ? and deleted_at is not null").param(post)
				.query(Long.class).single()).isEqualTo(admin.id());
		long warningId = jdbc.sql("""
				select w.id from warnings w join accounts a on a.id = w.account_id
				where w.account_id = ? and w.post_id = ? and w.reason = 'POST_DELETED' and a.status = 'WARNED'
				  and w.expires_at = w.started_at + interval '14 days'
				""").params(volunteer.id(), post).query(Long.class).single();
		assertThat(jdbc.sql("select count(*) from connection_requests where source_post_id = ?").param(post)
				.query(Long.class).single()).isOne();
		assertThat(events.stream(AccountWarnedEvent.class)).containsExactly(
				new AccountWarnedEvent(warningId, volunteer.id(), WarningReason.POST_DELETED, post,
						"Bài vi phạm"));
		assertThat(events.stream(PostDeletedEvent.class)).containsExactly(new PostDeletedEvent(post, volunteer.id()));
		assertProblem(delete(post, WARNING), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void blockingHidesPostsAndUnblockingRestoresThem() {
		long post = publish("PUBLIC");
		long cash = market.cashPackage(sponsor, "Gói vàng", 1_000_000);

		block();
		assertProblem(api.call(HttpMethod.GET, "/posts/" + post, null, null), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(market.interest(sponsorToken, "/posts/" + post, cash), HttpStatus.NOT_FOUND, "NOT_FOUND");

		api.call(HttpMethod.POST, "/admin/organizations/" + volunteer.id() + "/unblock", adminToken, null);
		assertThat(api.call(HttpMethod.GET, "/posts/" + post, null, null)).hasStatusOk();
	}

	@Test
	void revokedOrganizationLosesVerifiedOnlyPostsButKeepsRequests() {
		jdbc.sql("update accounts set is_verified = true where id = ?").param(sponsor.id()).update();
		long post = publish("VERIFIED_ONLY");
		long cash = market.cashPackage(sponsor, "Gói vàng", 1_000_000);
		assertThat(market.interest(sponsorToken, "/posts/" + post, cash)).hasStatus(HttpStatus.CREATED);

		assertThat(api.call(HttpMethod.POST, "/admin/organizations/" + sponsor.id() + "/revoke-verification",
				adminToken, WARNING)).hasStatusOk();

		assertProblem(api.call(HttpMethod.GET, "/posts/" + post, sponsorToken, null), HttpStatus.NOT_FOUND,
				"NOT_FOUND");
		assertThat(jdbc.sql("select count(*) from connection_requests where source_post_id = ?").param(post)
				.query(Long.class).single()).isOne();
	}

	@Test
	void onlyAdminsModeratePosts() {
		long post = publish("PUBLIC");

		assertProblem(api.call(HttpMethod.GET, "/admin/posts", volunteerToken, null), HttpStatus.FORBIDDEN,
				"FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, "/admin/posts/" + post + "/delete", sponsorToken, WARNING),
				HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	private long publish(String visibility) {
		return market.post(volunteerToken, postJson(tag, visibility, proposal));
	}

	private void block() {
		assertThat(api.call(HttpMethod.POST, "/admin/organizations/" + volunteer.id() + "/block", adminToken,
				"{\"reason\": \"Lừa đảo\"}")).hasStatusOk();
	}

	private MvcTestResult delete(long postId, String json) {
		return api.call(HttpMethod.POST, "/admin/posts/" + postId + "/delete", adminToken, json);
	}

	private List<Long> search(String query) {
		MvcTestResult result = api.call(HttpMethod.GET, "/admin/posts?" + query, adminToken, null);
		assertThat(result).hasStatusOk();
		return ids(result, "$.content[*].id");
	}

}

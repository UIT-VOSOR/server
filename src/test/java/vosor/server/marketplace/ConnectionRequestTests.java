package vosor.server.marketplace;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import static vosor.server.marketplace.MarketplaceFixtures.id;
import static vosor.server.marketplace.MarketplaceFixtures.ids;
import static vosor.server.marketplace.MarketplaceFixtures.postJson;

/** Apply (UC19), Interest (UC21), ghép đôi (BR20) và xóa yêu cầu (UC60). */
@AccountApiTest
class ConnectionRequestTests {

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEvents events;

	ApiClient api;

	AccountFixtures accounts;

	MarketplaceFixtures market;

	Login volunteer;

	Login sponsor;

	String volunteerToken;

	String sponsorToken;

	long proposal;

	long cash;

	String volunteerPost;

	String sponsorPost;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		market = new MarketplaceFixtures(jdbc, api);
		volunteer = accounts.account("VOLUNTEER");
		sponsor = accounts.account("SPONSOR");
		volunteerToken = api.token(volunteer);
		sponsorToken = api.token(sponsor);
		proposal = market.proposal(volunteer, "Mùa hè xanh");
		cash = market.cashPackage(sponsor, "Gói vàng", 10_000_000);
		volunteerPost = "/posts/" + market.post(volunteerToken, postJson("P", "PUBLIC", proposal));
		sponsorPost = "/posts/" + market.post(sponsorToken, postJson("S", "PUBLIC", null, cash));
	}

	@Test
	void applyAppearsInBothLists() {
		MvcTestResult sent = market.apply(volunteerToken, sponsorPost, proposal);

		assertThat(sent).hasStatus(HttpStatus.CREATED).bodyJson()
				.hasPathSatisfying("$.direction", v -> v.assertThat().isEqualTo("APPLY"))
				.hasPathSatisfying("$.matched", v -> v.assertThat().isEqualTo(false));
		long requestId = id(sent, "$.requestId");
		assertThat(sentBy(volunteerToken)).containsExactly(requestId);
		assertThat(receivedBy(sponsorToken)).containsExactly(requestId);
		assertThat(receivedBy(volunteerToken)).isEmpty();
		assertThat(sentBy(sponsorToken)).isEmpty();
		assertThat(events.stream(RequestSentEvent.class)).containsExactly(new RequestSentEvent(requestId,
				RequestDirection.APPLY, proposal, volunteer.id(), sponsor.id()));
	}

	@Test
	void interestListsReferencePackages() {
		long goods = market.goodsPackage(sponsor, "Nước");

		assertThat(market.interest(sponsorToken, volunteerPost, cash, goods)).hasStatus(HttpStatus.CREATED);

		MvcTestResult received = api.call(HttpMethod.GET, "/me/requests/received", volunteerToken, null);
		assertThat(ids(received, "$.content[0].packages[*].id")).containsExactly(cash, goods);
		assertThat(id(received, "$.content[0].partner.accountId")).isEqualTo(sponsor.id());
		assertThat(id(received, "$.content[0].proposal.id")).isEqualTo(proposal);
	}

	@Test
	void resendingReplacesPreviousRequest() {
		long first = id(market.interest(sponsorToken, volunteerPost, cash), "$.requestId");
		long goods = market.goodsPackage(sponsor, "Nước");

		long second = id(market.interest(sponsorToken, volunteerPost, goods), "$.requestId");

		assertThat(second).isNotEqualTo(first);
		assertThat(sentBy(sponsorToken)).containsExactly(second);
	}

	@Test
	void oppositeRequestsOpenPendingNegotiate() {
		long applyId = id(market.apply(volunteerToken, sponsorPost, proposal), "$.requestId");

		MvcTestResult matched = market.interest(sponsorToken, volunteerPost, cash);

		long negotiateId = id(matched, "$.negotiateId");
		assertThat(ApiClient.<Boolean>read(matched, "$.matched")).isTrue();
		assertThat(jdbc.sql("""
				select n.status::text || ':' || n.sponsor_decision || ':' || n.volunteer_decision || ':' || c.type
				from negotiates n join conversations c on c.id = n.conversation_id
				join volunteer_portfolios v on v.id = n.volunteer_portfolio_id and v.account_id = ?
				join sponsor_portfolios s on s.id = n.sponsor_portfolio_id and s.account_id = ?
				where n.id = ? and n.proposal_id = ?
				""").params(volunteer.id(), sponsor.id(), negotiateId, proposal).query(String.class).single())
				.isEqualTo("PENDING:0:0:NEGOTIATE");
		assertThat(jdbc.sql("""
				select p.account_id from conversation_participants p
				join negotiates n on n.conversation_id = p.conversation_id where n.id = ?
				""").param(negotiateId).query(Long.class).list())
				.containsExactlyInAnyOrder(volunteer.id(), sponsor.id());
		assertThat(jdbc.sql("select count(*) from connection_requests where negotiate_id = ?").param(negotiateId)
				.query(Long.class).single()).isEqualTo(2);
		assertThat(events.stream(RequestsMatchedEvent.class)).containsExactly(
				new RequestsMatchedEvent(negotiateId, proposal, volunteer.id(), sponsor.id()));

		assertThat(sentBy(volunteerToken)).isEmpty();
		assertProblem(delete(volunteerToken, applyId), HttpStatus.CONFLICT, "REQUEST_MATCHED");
		assertProblem(market.apply(volunteerToken, sponsorPost, proposal), HttpStatus.CONFLICT,
				"PAIR_ALREADY_MATCHED");
	}

	@Test
	void cancelledPairCanNeverSendAgain() {
		market.apply(volunteerToken, sponsorPost, proposal);
		market.interest(sponsorToken, volunteerPost, cash);
		jdbc.sql("update negotiates set status = 'CANCEL' where proposal_id = ?").param(proposal).update();

		assertProblem(market.apply(volunteerToken, sponsorPost, proposal), HttpStatus.CONFLICT, "PAIR_CANCELLED");
		assertProblem(market.interest(sponsorToken, volunteerPost, cash), HttpStatus.CONFLICT, "PAIR_CANCELLED");
		assertThat(market.apply(volunteerToken, sponsorPost, market.proposal(volunteer, "Khác")))
				.hasStatus(HttpStatus.CREATED);
	}

	/** Bài nguồn bị ẩn hoặc xóa không cản việc đáp lại; yêu cầu đáp lại ghi cùng nguồn. */
	@ParameterizedTest
	@CsvSource({ "ONLY_ME,", "PUBLIC, DELETE" })
	void replyWorksWhenSourcePostIsGone(String visibility, String delete) {
		long applyId = id(market.apply(volunteerToken, sponsorPost, proposal), "$.requestId");
		api.call(HttpMethod.PUT, sponsorPost, sponsorToken, postJson("S", visibility, null, cash));
		if (delete != null) {
			api.call(HttpMethod.DELETE, sponsorPost, sponsorToken, null);
		}

		MvcTestResult reply = market.interest(sponsorToken, "/requests/" + applyId, cash);

		assertThat(ApiClient.<Boolean>read(reply, "$.matched")).isTrue();
		assertThat(jdbc.sql("select distinct source_post_id from connection_requests where proposal_id = ?")
				.param(proposal).query(Long.class).list())
				.containsExactly(Long.parseLong(sponsorPost.substring("/posts/".length())));
	}

	@Test
	void volunteerRepliesToInterestWithItsProposal() {
		long interestId = id(market.interest(sponsorToken, volunteerPost, cash), "$.requestId");

		market.setStatus("proposals", proposal, "CLOSED");
		assertProblem(replyWithApply(interestId), HttpStatus.CONFLICT, "ATTACHMENT_NOT_OPEN");

		market.setStatus("proposals", proposal, "OPEN");
		MvcTestResult reply = replyWithApply(interestId);
		assertThat(ApiClient.<Boolean>read(reply, "$.matched")).isTrue();
		assertThat(jdbc.sql("select proposal_id from negotiates where id = ?").param(id(reply, "$.negotiateId"))
				.query(Long.class).single()).isEqualTo(proposal);
	}

	@Test
	void onlyRecipientCanReply() {
		long applyId = id(market.apply(volunteerToken, sponsorPost, proposal), "$.requestId");
		Login other = accounts.account("SPONSOR");
		long othersPackage = market.cashPackage(other, "Gói", 1);

		assertProblem(market.interest(api.token(other), "/requests/" + applyId, othersPackage),
				HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(replyWithApply(applyId), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void replyRequiresOpenProposalAndUnblockedPartner() {
		long applyId = id(market.apply(volunteerToken, sponsorPost, proposal), "$.requestId");

		market.setStatus("proposals", proposal, "CLOSED");
		assertProblem(market.interest(sponsorToken, "/requests/" + applyId, cash), HttpStatus.CONFLICT,
				"ATTACHMENT_NOT_OPEN");

		market.setStatus("proposals", proposal, "OPEN");
		accounts.setStatus(volunteer.id(), "BLOCKED");
		assertProblem(market.interest(sponsorToken, "/requests/" + applyId, cash), HttpStatus.CONFLICT,
				"PARTNER_BLOCKED");
	}

	@Test
	void rejectsSendingThroughUnavailablePost() {
		String verifiedOnly = "/posts/"
				+ market.post(sponsorToken, postJson("S", "VERIFIED_ONLY", null, cash));
		assertProblem(market.apply(volunteerToken, verifiedOnly, proposal), HttpStatus.NOT_FOUND, "NOT_FOUND");

		long closed = market.cashPackage(sponsor, "Gói đóng", 1);
		String partlyClosed = "/posts/" + market.post(sponsorToken, postJson("S", "PUBLIC", null, cash, closed));
		market.setStatus("packages", closed, "CLOSED");
		assertProblem(market.apply(volunteerToken, partlyClosed, proposal), HttpStatus.CONFLICT,
				"POST_NOT_ACCEPTING_REQUESTS");

		assertProblem(market.apply(volunteerToken, volunteerPost, proposal), HttpStatus.BAD_REQUEST,
				"INVALID_REQUEST_TARGET");

		accounts.setStatus(sponsor.id(), "BLOCKED");
		assertProblem(market.apply(volunteerToken, sponsorPost, proposal), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	@Test
	void rejectsWrongRoleAndAttachments() {
		assertProblem(market.apply(sponsorToken, sponsorPost, proposal), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(market.interest(volunteerToken, volunteerPost, cash), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(market.interest(sponsorToken, volunteerPost), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertProblem(market.apply(volunteerToken, sponsorPost,
				market.proposal(accounts.account("VOLUNTEER"), "Khác")), HttpStatus.BAD_REQUEST,
				"ATTACHMENT_NOT_FOUND");
		market.setStatus("proposals", proposal, "CLOSED");
		assertProblem(market.apply(volunteerToken, sponsorPost, proposal), HttpStatus.CONFLICT,
				"ATTACHMENT_NOT_OPEN");
	}

	@Test
	void onlySenderCanDelete() {
		long interestId = id(market.interest(sponsorToken, volunteerPost, cash), "$.requestId");

		assertProblem(delete(volunteerToken, interestId), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(delete(api.token(accounts.account("SPONSOR")), interestId), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertThat(delete(sponsorToken, interestId)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(receivedBy(volunteerToken)).isEmpty();
		assertThat(ApiClient.<Boolean>read(market.apply(volunteerToken, sponsorPost, proposal), "$.matched"))
				.isFalse();
	}

	/** Không có khóa theo cặp thì hai giao dịch không thấy nhau và không bên nào ghép đôi. */
	@RepeatedTest(5)
	void simultaneousOppositeRequestsAlwaysMatchOnce() throws Exception {
		List<MvcTestResult> results = together(() -> market.apply(volunteerToken, sponsorPost, proposal),
				() -> market.interest(sponsorToken, volunteerPost, cash));

		assertThat(results).allSatisfy(result -> assertThat(result).hasStatus(HttpStatus.CREATED));
		assertThat(results.stream().map(result -> ApiClient.<Boolean>read(result, "$.matched")))
				.containsExactlyInAnyOrder(true, false);
		assertThat(jdbc.sql("select count(*) from negotiates where proposal_id = ?").param(proposal)
				.query(Long.class).single()).isEqualTo(1);
	}

	@RepeatedTest(5)
	void simultaneousResendsKeepOneRequest() throws Exception {
		List<MvcTestResult> results = together(() -> market.apply(volunteerToken, sponsorPost, proposal),
				() -> market.apply(volunteerToken, sponsorPost, proposal));

		assertThat(results).allSatisfy(result -> assertThat(result).hasStatus(HttpStatus.CREATED));
		assertThat(sentBy(volunteerToken)).hasSize(1);
	}

	private static List<MvcTestResult> together(Callable<MvcTestResult> first, Callable<MvcTestResult> second)
			throws Exception {
		CyclicBarrier start = new CyclicBarrier(2);
		try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
			Future<MvcTestResult> a = executor.submit(() -> {
				start.await();
				return first.call();
			});
			Future<MvcTestResult> b = executor.submit(() -> {
				start.await();
				return second.call();
			});
			return List.of(a.get(), b.get());
		}
	}

	private MvcTestResult replyWithApply(long requestId) {
		return api.call(HttpMethod.POST, "/requests/" + requestId + "/apply", volunteerToken, null);
	}

	private MvcTestResult delete(String token, long requestId) {
		return api.call(HttpMethod.DELETE, "/requests/" + requestId, token, null);
	}

	private List<Long> sentBy(String token) {
		return ids(api.call(HttpMethod.GET, "/me/requests/sent", token, null), "$.content[*].id");
	}

	private List<Long> receivedBy(String token) {
		return ids(api.call(HttpMethod.GET, "/me/requests/received", token, null), "$.content[*].id");
	}

}

package vosor.server.marketplace;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountApiTest;
import vosor.server.account.AccountFixtures;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.ApiClient;
import vosor.server.portfolio.PackageUpdatedEvent;
import vosor.server.portfolio.ProposalUpdatedEvent;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;
import static vosor.server.marketplace.MarketplaceFixtures.ids;
import static vosor.server.marketplace.MarketplaceFixtures.postJson;

/** Bài đăng (UC51, UC57, UC58), xem và tìm kiếm Marketplace (UC07, UC08). */
@AccountApiTest
class PostTests {

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEvents events;

	@Autowired
	ApplicationEventPublisher publisher;

	@Autowired
	TransactionTemplate transactions;

	ApiClient api;

	AccountFixtures accounts;

	MarketplaceFixtures market;

	Login volunteer;

	Login sponsor;

	String volunteerToken;

	String sponsorToken;

	long proposal;

	long cash;

	/** Có trong mọi caption của test, để không lẫn với bài của test khác. */
	String tag;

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
		tag = "t" + UUID.randomUUID().toString().replace("-", "");
	}

	@Nested
	class Writing {

		@Test
		void volunteerPublishesProposal() {
			MvcTestResult result = publish(volunteerToken, postJson(" Xin tài trợ ", "PUBLIC", proposal));

			assertThat(result).hasStatus(HttpStatus.CREATED).bodyJson()
					.hasPathSatisfying("$.caption", v -> v.assertThat().isEqualTo("Xin tài trợ"))
					.hasPathSatisfying("$.author.organizationType", v -> v.assertThat().isEqualTo("VOLUNTEER"))
					.hasPathSatisfying("$.proposal.name", v -> v.assertThat().isEqualTo("Mùa hè xanh"))
					.hasPathSatisfying("$.packages.length()", v -> v.assertThat().isEqualTo(0));
			assertThat(events.stream(PostPublishedEvent.class))
					.contains(new PostPublishedEvent(MarketplaceFixtures.id(result, "$.id"), volunteer.id()));
		}

		@Test
		void sponsorPublishesSeveralPackages() {
			long goods = market.goodsPackage(sponsor, "Nước uống");

			MvcTestResult result = publish(sponsorToken, postJson("Tài trợ", "PUBLIC", null, cash, goods));

			assertThat(result).hasStatus(HttpStatus.CREATED);
			assertThat(ids(result, "$.packages[*].id")).containsExactly(cash, goods);
			assertThat(ApiClient.<List<String>>read(result, "$.packages[*].items[*].name"))
					.containsExactly("Nước suối");
		}

		@Test
		void rejectsWrongAttachments() {
			long othersProposal = market.proposal(accounts.account("VOLUNTEER"), "Khác");

			assertProblem(publish(volunteerToken, postJson("A", "PUBLIC", null)), HttpStatus.BAD_REQUEST,
					"INVALID_ATTACHMENT");
			assertProblem(publish(volunteerToken, postJson("A", "PUBLIC", proposal, cash)), HttpStatus.BAD_REQUEST,
					"INVALID_ATTACHMENT");
			assertProblem(publish(sponsorToken, postJson("A", "PUBLIC", null)), HttpStatus.BAD_REQUEST,
					"INVALID_ATTACHMENT");
			assertProblem(publish(volunteerToken, postJson("A", "PUBLIC", othersProposal)), HttpStatus.BAD_REQUEST,
					"ATTACHMENT_NOT_FOUND");
			market.setStatus("proposals", proposal, "CLOSED");
			assertProblem(publish(volunteerToken, postJson("A", "PUBLIC", proposal)), HttpStatus.CONFLICT,
					"ATTACHMENT_NOT_OPEN");
		}

		@Test
		void rejectsMissingCaptionGuestAndBlockedAccount() {
			assertProblem(publish(volunteerToken, postJson(" ", "PUBLIC", proposal)), HttpStatus.BAD_REQUEST,
					"VALIDATION_FAILED");
			assertProblem(publish(null, postJson("A", "PUBLIC", proposal)), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
			accounts.setStatus(volunteer.id(), "BLOCKED");
			assertProblem(publish(volunteerToken, postJson("A", "PUBLIC", proposal)), HttpStatus.FORBIDDEN,
					"ACCOUNT_BLOCKED");
		}

		/** Chỉ phần đính kèm thêm mới mới cần Open (UC57-BR2). */
		@Test
		void updateKeepsClosedAttachmentButRejectsNewClosedOne() {
			long postId = market.post(sponsorToken, postJson("Cũ", "PUBLIC", null, cash));
			long closed = market.cashPackage(sponsor, "Gói đóng", 1);
			market.setStatus("packages", cash, "CLOSED");
			market.setStatus("packages", closed, "CLOSED");

			assertThat(update(sponsorToken, postId, postJson("Mới", "ONLY_ME", null, cash))).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.caption", v -> v.assertThat().isEqualTo("Mới"))
					.hasPathSatisfying("$.visibility", v -> v.assertThat().isEqualTo("ONLY_ME"));
			assertProblem(update(sponsorToken, postId, postJson("Mới", "PUBLIC", null, cash, closed)),
					HttpStatus.CONFLICT, "ATTACHMENT_NOT_OPEN");
		}

		@Test
		void onlyOwnerCanChangePost() {
			long publicPost = market.post(volunteerToken, postJson("A", "PUBLIC", proposal));
			long hiddenPost = market.post(volunteerToken, postJson("A", "ONLY_ME", proposal));

			assertProblem(delete(sponsorToken, publicPost), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(update(sponsorToken, publicPost, postJson("B", "PUBLIC", null, cash)),
					HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(delete(sponsorToken, hiddenPost), HttpStatus.NOT_FOUND, "NOT_FOUND");
		}

		@Test
		void deletedPostDisappears() {
			long postId = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));

			assertThat(delete(volunteerToken, postId)).hasStatus(HttpStatus.NO_CONTENT);

			assertProblem(view(volunteerToken, postId), HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertThat(search(volunteerToken, "")).isEmpty();
			assertProblem(delete(volunteerToken, postId), HttpStatus.NOT_FOUND, "NOT_FOUND");
		}

	}

	@Nested
	class Viewing {

		@Test
		void appliesVisibilityToListAndSinglePost() {
			long open = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));
			long verifiedOnly = market.post(volunteerToken, postJson(tag, "VERIFIED_ONLY", proposal));
			long mine = market.post(volunteerToken, postJson(tag, "ONLY_ME", proposal));

			assertThat(search(null, "")).containsExactly(open);
			assertThat(search(sponsorToken, "")).containsExactly(open);
			assertThat(search(volunteerToken, "")).containsExactly(mine, verifiedOnly, open);
			assertProblem(view(null, verifiedOnly), HttpStatus.NOT_FOUND, "NOT_FOUND");

			accounts.setVerified(sponsor.id(), true);
			assertThat(search(sponsorToken, "")).containsExactly(verifiedOnly, open);
			assertThat(view(sponsorToken, verifiedOnly)).hasStatusOk();
			assertProblem(view(sponsorToken, mine), HttpStatus.NOT_FOUND, "NOT_FOUND");

			accounts.setStatus(sponsor.id(), "BLOCKED");
			assertThat(search(sponsorToken, "")).containsExactly(open);
		}

		@Test
		void hidesPostsOfBlockedAuthorUntilUnblocked() {
			long postId = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));

			accounts.setStatus(volunteer.id(), "BLOCKED");
			assertThat(search(null, "")).isEmpty();
			assertProblem(view(null, postId), HttpStatus.NOT_FOUND, "NOT_FOUND");

			accounts.setStatus(volunteer.id(), "NORMAL");
			assertThat(search(null, "")).containsExactly(postId);
		}

		/** Bài không xem được xen giữa không làm trang thiếu phần tử. */
		@Test
		void pagesWithoutGapsOrDuplicates() {
			long first = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));
			long second = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));
			market.post(volunteerToken, postJson(tag, "ONLY_ME", proposal));
			long third = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));

			MvcTestResult page = list(null, "?keyword=" + tag + "&size=2");
			assertThat(ids(page, "$.content[*].id")).containsExactly(third, second);
			MvcTestResult last = list(null, "?keyword=" + tag + "&size=2&cursor=" + read(page, "$.nextCursor"));
			assertThat(ids(last, "$.content[*].id")).containsExactly(first);
			assertThat(ApiClient.<Object>read(last, "$.nextCursor")).isNull();
		}

	}

	@Nested
	class Searching {

		@ParameterizedTest
		@ValueSource(strings = { "ĐỒNG HÀNH", "dong hanh", "hành đồng", "ong han", "mua he xanh", "mo ta chuong trinh",
				"giảm 50%" })
		void findsByWordsOrSubstringIgnoringCaseAndAccents(String keyword) {
			long postId = market.post(volunteerToken, postJson("Đồng  hành giảm 50% " + tag, "PUBLIC", proposal));

			assertThat(searchAll(keyword)).contains(postId);
		}

		/** Không tìm gần đúng, và ký tự đại diện của LIKE được hiểu theo nghĩa đen. */
		@ParameterizedTest
		@ValueSource(strings = { "dong hanx", "d_ng hanh", "dong%anh", "on", "!!!" })
		void doesNotMatchTyposOrWildcards(String keyword) {
			long postId = market.post(volunteerToken, postJson("Đồng hành " + tag, "PUBLIC", proposal));

			assertThat(searchAll(keyword)).doesNotContain(postId);
		}

		@ParameterizedTest
		@CsvSource(delimiter = '|', textBlock = """
				scaleLevels=REGIONAL                   | P
				scaleLevels=SCHOOL,REGIONAL            | P
				scaleLevels=SCHOOL                     |
				minParticipants=100&maxParticipants=100 | P
				minParticipants=101                    |
				minBudget=4000000&maxBudget=5000000    | P
				maxBudget=4999999                      |
				packageType=CASH                       | S
				packageType=IN_KIND                    | S
				minCashAmount=10000000                 | S
				minCashAmount=2000000&maxCashAmount=9000000 |
				maxCashAmount=1000000                  | S
				packageType=CASH&minBudget=1           |
				""")
		void filtersByCriteria(String criteria, String expected) {
			long byVolunteer = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));
			long small = market.cashPackage(sponsor, "Gói nhỏ", 1_000_000);
			long bySponsor = market.post(sponsorToken,
					postJson(tag, "PUBLIC", null, cash, small, market.goodsPackage(sponsor, "Nước")));

			List<Long> found = search(null, "&" + criteria);

			assertThat(found).isEqualTo(expected == null ? List.of()
					: List.of(expected.equals("P") ? byVolunteer : bySponsor));
		}

		@Test
		void filtersByAnyOfFields() {
			long sport = fieldId("Thể thao");
			long art = fieldId("Nghệ thuật");
			jdbc.sql("insert into proposal_fields (proposal_id, field_id) values (?, ?)").params(proposal, sport)
					.update();
			long postId = market.post(volunteerToken, postJson(tag, "PUBLIC", proposal));

			assertThat(search(null, "&fieldIds=" + sport + "," + art)).containsExactly(postId);
			assertThat(search(null, "&fieldIds=" + art)).isEmpty();
		}

		@Test
		void rejectsInvalidCriteria() {
			assertThat(list(null, "?packageType=GOLD")).hasStatus(HttpStatus.BAD_REQUEST);
			assertThat(list(null, "?keyword=" + "a".repeat(201))).hasStatus(HttpStatus.BAD_REQUEST);
		}

		@Test
		void editedPostIsSearchableByNewContentOnly() {
			long postId = market.post(volunteerToken, postJson("cu" + tag, "PUBLIC", proposal));

			update(volunteerToken, postId, postJson("moi" + tag, "PUBLIC", proposal));

			assertThat(searchAll("moi" + tag)).containsExactly(postId);
			assertThat(searchAll("cu" + tag)).isEmpty();
		}

		@Test
		void followsChangesOfAttachedProposalAndPackage() {
			long byVolunteer = market.post(volunteerToken, postJson("A", "PUBLIC", proposal));
			long bySponsor = market.post(sponsorToken, postJson("B", "PUBLIC", null, cash));
			jdbc.sql("update proposals set name = ? where id = ?").params("P" + tag, proposal).update();
			jdbc.sql("update packages set name = ? where id = ?").params("K" + tag, cash).update();

			transactions.executeWithoutResult(status -> {
				publisher.publishEvent(new ProposalUpdatedEvent(proposal));
				publisher.publishEvent(new PackageUpdatedEvent(cash));
			});

			Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
				assertThat(searchAll("p" + tag)).containsExactly(byVolunteer);
				assertThat(searchAll("k" + tag)).containsExactly(bySponsor);
			});
		}

	}

	private long fieldId(String name) {
		return jdbc.sql("select id from fields where name = ?").param(name).query(Long.class).single();
	}

	private MvcTestResult publish(String token, String json) {
		return api.call(HttpMethod.POST, "/posts", token, json);
	}

	private MvcTestResult update(String token, long postId, String json) {
		return api.call(HttpMethod.PUT, "/posts/" + postId, token, json);
	}

	private MvcTestResult delete(String token, long postId) {
		return api.call(HttpMethod.DELETE, "/posts/" + postId, token, null);
	}

	private MvcTestResult view(String token, long postId) {
		return api.call(HttpMethod.GET, "/posts/" + postId, token, null);
	}

	private MvcTestResult list(String token, String query) {
		return api.call(HttpMethod.GET, "/posts" + query, token, null);
	}

	/** Các bài của test này, kèm tiêu chí. */
	private List<Long> search(String token, String criteria) {
		return ids(list(token, "?keyword=" + tag + criteria), "$.content[*].id");
	}

	private List<Long> searchAll(String keyword) {
		MvcTestResult result = list(null, "?size=100&keyword=" + keyword);
		assertThat(result).hasStatusOk();
		return ids(result, "$.content[*].id");
	}

}

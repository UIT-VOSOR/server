package vosor.server.portfolio;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.awaitility.Awaitility;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountApiTest;
import vosor.server.account.AccountFixtures;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.ApiClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;

/** Proposal (UC10–UC12), Package (UC15–UC17), Open/Closed (UC52) và danh sách công khai (UC06). */
@AccountApiTest
class ProposalPackageTests {

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ApplicationEvents events;

	@Autowired
	TransactionTemplate transactions;

	@Autowired
	ProposalClosing closing;

	ApiClient api;

	AccountFixtures accounts;

	Login volunteer;

	Login sponsor;

	String volunteerToken;

	String sponsorToken;

	long field;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		volunteer = accounts.account("VOLUNTEER");
		sponsor = accounts.account("SPONSOR");
		volunteerToken = api.token(volunteer);
		sponsorToken = api.token(sponsor);
		field = fieldId("Thể thao");
	}

	@Nested
	class Proposals {

		@Test
		void createsWithDefaultAndCustomFields() {
			MvcTestResult result = post(volunteerToken, "/proposals", """
					{"name": " Mùa hè xanh ", "description": " ", "fieldIds": [%d], "participantCount": 100,
					 "scaleLevel": "REGIONAL", "location": "TP.HCM", "startDate": "2027-07-01", "endDate": "2027-07-01",
					 "requiredBudget": 5000000, "offeredBenefits": "Logo",
					 "customFields": [{"label": "Fanpage", "value": "fb"}, {"label": " ", "value": ""},
					                  {"label": "Ghi chú"}]}""".formatted(field));

			assertThat(result).hasStatus(HttpStatus.CREATED).bodyJson()
					.hasPathSatisfying("$.name", v -> v.assertThat().isEqualTo("Mùa hè xanh"))
					.hasPathSatisfying("$.description", v -> v.assertThat().isNull())
					.hasPathSatisfying("$.ownerAccountId", v -> v.assertThat().isEqualTo((int) volunteer.id()))
					.hasPathSatisfying("$.fieldIds[0]", v -> v.assertThat().isEqualTo((int) field))
					.hasPathSatisfying("$.participantCount", v -> v.assertThat().isEqualTo(100))
					.hasPathSatisfying("$.scaleLevel", v -> v.assertThat().isEqualTo("REGIONAL"))
					.hasPathSatisfying("$.endDate", v -> v.assertThat().isEqualTo("2027-07-01"))
					.hasPathSatisfying("$.requiredBudget", v -> v.assertThat().isEqualTo(5000000))
					.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("OPEN"));
			assertThat(ApiClient.<List<String>>read(result, "$.customFields[*].label"))
					.containsExactly("Fanpage", "Ghi chú");
		}

		@ParameterizedTest
		@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
				"name": " "                                       | VALIDATION_FAILED
				"startDate": null                                 | VALIDATION_FAILED
				"fieldIds": []                                    | VALIDATION_FAILED
				"fieldIds": [null]                                | VALIDATION_FAILED
				"participantCount": 0                             | VALIDATION_FAILED
				"requiredBudget": -1                              | VALIDATION_FAILED
				"requiredBudget": 1.5                             | VALIDATION_FAILED
				"requiredBudget": 1000000000000000                | VALIDATION_FAILED
				"endDate": "2027-06-30"                           | INVALID_DATE_RANGE
				"customFields": [{"value": "x"}]                  | CUSTOM_FIELD_LABEL_REQUIRED
				"customFields": [null]                            | VALIDATION_FAILED
				"fieldIds": [999999]                              | FIELD_NOT_FOUND
				""")
		void rejectsInvalidContent(String override, String code) {
			assertProblem(post(volunteerToken, "/proposals", proposalJson("A", override)), HttpStatus.BAD_REQUEST,
					code);
		}

		@Test
		void rejectsTooLongText() {
			assertProblem(post(volunteerToken, "/proposals", proposalJson("a".repeat(256), null)),
					HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			assertProblem(post(volunteerToken, "/proposals",
					proposalJson("A", "\"location\": \"" + "a".repeat(501) + "\"")), HttpStatus.BAD_REQUEST,
					"VALIDATION_FAILED");
		}

		@Test
		void updateReplacesContentAndKeepsStatus() {
			long id = proposal();
			changeStatus(volunteerToken, "/proposals/" + id, "CLOSED");

			MvcTestResult result = put(volunteerToken, "/proposals/" + id, """
					{"name": "Mới", "fieldIds": [%d], "startDate": "2027-08-01",
					 "customFields": [{"label": "B", "value": "2"}]}""".formatted(fieldId("Nghệ thuật")));

			assertThat(result).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.name", v -> v.assertThat().isEqualTo("Mới"))
					.hasPathSatisfying("$.participantCount", v -> v.assertThat().isNull())
					.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("CLOSED"))
					.hasPathSatisfying("$.fieldIds[0]", v -> v.assertThat().isEqualTo((int) fieldId("Nghệ thuật")))
					.hasPathSatisfying("$.fieldIds.length()", v -> v.assertThat().isEqualTo(1))
					.hasPathSatisfying("$.customFields[0].label", v -> v.assertThat().isEqualTo("B"));
			assertThat(events.stream(ProposalUpdatedEvent.class)).contains(new ProposalUpdatedEvent(id));
		}

		@Test
		void updateReachesMarketplaceSearch() {
			long id = proposal();
			publish(id);
			String word = "p" + UUID.randomUUID().toString().replace("-", "");

			put(volunteerToken, "/proposals/" + id, proposalJson(word, null));

			Awaitility.await().atMost(Duration.ofSeconds(10))
					.untilAsserted(() -> assertThat(ids(get(null, "/posts?keyword=" + word))).hasSize(1));
		}

		@Test
		void deletesOnlyWhenNeverAttached() {
			long unused = proposal();
			long attached = proposal();
			long postId = publish(attached);
			assertThat(api.call(HttpMethod.DELETE, "/posts/" + postId, volunteerToken, null))
					.hasStatus(HttpStatus.NO_CONTENT);

			assertThat(delete(volunteerToken, "/proposals/" + unused)).hasStatus(HttpStatus.NO_CONTENT);
			assertProblem(get(null, "/proposals/" + unused), HttpStatus.NOT_FOUND, "NOT_FOUND");
			// Bài đăng đã xóa mềm vẫn tính là đã từng đính kèm
			assertProblem(delete(volunteerToken, "/proposals/" + attached), HttpStatus.CONFLICT, "ALREADY_ATTACHED");
			assertThat(get(null, "/proposals/" + attached)).hasStatusOk();
		}

	}

	@Nested
	class Packages {

		@Test
		void createsCashAndInKind() {
			assertThat(post(sponsorToken, "/packages", cashJson(200_000_000))).hasStatus(HttpStatus.CREATED).bodyJson()
					.hasPathSatisfying("$.cashAmount", v -> v.assertThat().isEqualTo(200000000))
					.hasPathSatisfying("$.items.length()", v -> v.assertThat().isEqualTo(0))
					.hasPathSatisfying("$.customFields[0].value", v -> v.assertThat().isEqualTo("1"))
					.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("OPEN"));

			MvcTestResult goods = post(sponsorToken, "/packages", goodsJson("""
					{"name": "Nước", "quantity": 200, "unit": "chai", "estimatedValue": 1000000},
					{"name": "Áo", "quantity": 50}"""));
			assertThat(goods).hasStatus(HttpStatus.CREATED);
			assertThat(ApiClient.<List<String>>read(goods, "$.items[*].name")).containsExactly("Nước", "Áo");
		}

		@ParameterizedTest
		@CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
				"type": null                                                            | VALIDATION_FAILED
				"type": "CASH"                                                          | PACKAGE_VALUE_REQUIRED
				"type": "CASH", "cashAmount": 0                                         | VALIDATION_FAILED
				"type": "CASH", "cashAmount": 200000001                                 | VALIDATION_FAILED
				"type": "CASH", "cashAmount": 1, "items": [{"name": "A", "quantity": 1}] | PACKAGE_VALUE_MISMATCH
				"type": "IN_KIND"                                                       | PACKAGE_VALUE_REQUIRED
				"type": "IN_KIND", "items": []                                          | PACKAGE_VALUE_REQUIRED
				"type": "IN_KIND", "cashAmount": 1, "items": [{"name": "A", "quantity": 1}] | PACKAGE_VALUE_MISMATCH
				"type": "IN_KIND", "items": [{"name": "", "quantity": 1}]               | VALIDATION_FAILED
				"type": "IN_KIND", "items": [{"name": "A"}]                             | VALIDATION_FAILED
				"type": "IN_KIND", "items": [{"name": "A", "quantity": 0}]              | VALIDATION_FAILED
				"type": "IN_KIND", "items": [{"id": 1, "name": "A", "quantity": 1}]     | PACKAGE_ITEM_NOT_FOUND
				""")
		void rejectsInvalidContent(String content, String code) {
			assertProblem(post(sponsorToken, "/packages", packageJson(content)), HttpStatus.BAD_REQUEST, code);
		}

		/** Hiện vật giữ lại không đổi id, nên mục checklist vẫn trỏ tới nó (UC16-BR3). */
		@Test
		void updateKeepsItemIdsAndDetachesDeletedItemsFromChecklist() {
			MvcTestResult created = post(sponsorToken, "/packages", goodsJson("""
					{"name": "Nước", "quantity": 200}, {"name": "Áo", "quantity": 50}"""));
			long id = id(created);
			long water = ApiClient.<Number>read(created, "$.items[0].id").longValue();
			long shirt = ApiClient.<Number>read(created, "$.items[1].id").longValue();
			long negotiateId = negotiate(proposal(), "SIGNED");
			checklistItem(negotiateId, id, water);
			checklistItem(negotiateId, id, shirt);

			MvcTestResult updated = put(sponsorToken, "/packages/" + id, goodsJson("""
					{"name": "Bút", "quantity": 1}, {"id": %d, "name": "Áo thun", "quantity": 60}""".formatted(shirt)));

			assertThat(updated).hasStatusOk();
			assertThat(ApiClient.<List<String>>read(updated, "$.items[*].name")).containsExactly("Bút", "Áo thun");
			assertThat(ApiClient.<Number>read(updated, "$.items[1].id").longValue()).isEqualTo(shirt);
			assertThat(jdbc.sql("""
					select coalesce(source_package_item_id, 0) from checklist_items where negotiate_id = ? order by id
					""").param(negotiateId).query(Long.class).list()).containsExactly(0L, shirt);
			assertThat(events.stream(PackageUpdatedEvent.class)).contains(new PackageUpdatedEvent(id));
		}

		@Test
		void rejectsRepeatedItemId() {
			MvcTestResult created = post(sponsorToken, "/packages", goodsJson("{\"name\": \"A\", \"quantity\": 1}"));
			int item = read(created, "$.items[0].id");
			String repeated = "{\"id\": %d, \"name\": \"A\", \"quantity\": 1}".formatted(item);

			assertProblem(put(sponsorToken, "/packages/" + id(created), goodsJson(repeated + "," + repeated)),
					HttpStatus.BAD_REQUEST, "PACKAGE_ITEM_NOT_FOUND");
		}

		@Test
		void changesTypeAndDropsItems() {
			long id = id(post(sponsorToken, "/packages", goodsJson("{\"name\": \"A\", \"quantity\": 1}")));

			assertThat(put(sponsorToken, "/packages/" + id, cashJson(5))).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.type", v -> v.assertThat().isEqualTo("CASH"))
					.hasPathSatisfying("$.items.length()", v -> v.assertThat().isEqualTo(0));
		}

		@Test
		void deletesOnlyWhenNeverAttached() {
			long unused = cashPackage();
			long attached = cashPackage();
			assertThat(post(sponsorToken, "/posts", """
					{"caption": "A", "visibility": "PUBLIC", "packageIds": [%d]}""".formatted(attached)))
					.hasStatus(HttpStatus.CREATED);

			assertThat(delete(sponsorToken, "/packages/" + unused)).hasStatus(HttpStatus.NO_CONTENT);
			assertProblem(delete(sponsorToken, "/packages/" + attached), HttpStatus.CONFLICT, "ALREADY_ATTACHED");
		}

	}

	@Nested
	class OpenAndClosed {

		@Test
		void ownerClosesAndReopens() {
			String path = "/proposals/" + proposal();

			assertStatus(changeStatus(volunteerToken, path, "CLOSED"), "CLOSED");
			assertStatus(changeStatus(volunteerToken, path, "CLOSED"), "CLOSED");
			assertStatus(changeStatus(volunteerToken, path, "OPEN"), "OPEN");
			assertProblem(put(volunteerToken, path + "/status", "{}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		}

		@ParameterizedTest
		@ValueSource(strings = { "PENDING", "LIVE" })
		void cannotCloseWhileInActivePresentSession(String sessionStatus) {
			long proposalId = proposal();
			long packageId = cashPackage();
			presentSession(volunteer, sessionStatus, proposalId, null);
			presentSession(sponsor, sessionStatus, null, packageId);

			assertProblem(changeStatus(volunteerToken, "/proposals/" + proposalId, "CLOSED"), HttpStatus.CONFLICT,
					"ATTACHMENT_IN_USE");
			assertProblem(changeStatus(sponsorToken, "/packages/" + packageId, "CLOSED"), HttpStatus.CONFLICT,
					"ATTACHMENT_IN_USE");
		}

		@Test
		void cannotCloseWhileNegotiateIsPending() {
			long proposalId = proposal();
			long packageId = cashPackage();
			long negotiateId = negotiate(proposalId, "PENDING");
			jdbc.sql("insert into negotiate_packages (negotiate_id, package_id, selected_by) values (?, ?, ?)")
					.params(negotiateId, packageId, sponsor.id()).update();

			assertProblem(changeStatus(volunteerToken, "/proposals/" + proposalId, "CLOSED"), HttpStatus.CONFLICT,
					"ATTACHMENT_IN_USE");
			assertProblem(changeStatus(sponsorToken, "/packages/" + packageId, "CLOSED"), HttpStatus.CONFLICT,
					"ATTACHMENT_IN_USE");

			jdbc.sql("update negotiates set status = 'SIGNED' where id = ?").param(negotiateId).update();
			assertStatus(changeStatus(volunteerToken, "/proposals/" + proposalId, "CLOSED"), "CLOSED");
			assertStatus(changeStatus(sponsorToken, "/packages/" + packageId, "CLOSED"), "CLOSED");
		}

		@Test
		void canCloseAfterPresentSessionEnded() {
			long proposalId = proposal();
			presentSession(volunteer, "ENDED", proposalId, null);

			assertStatus(changeStatus(volunteerToken, "/proposals/" + proposalId, "CLOSED"), "CLOSED");
		}

		/** Đóng trong lúc giao dịch ghép đôi chưa commit thì phải chờ, rồi thấy Negotiate mới. */
		@Test
		void closingWaitsForConcurrentMatching() throws Exception {
			long proposalId = proposal();
			CountDownLatch inserted = new CountDownLatch(1);
			CountDownLatch commit = new CountDownLatch(1);
			CompletableFuture<Void> matching = CompletableFuture
					.runAsync(() -> transactions.executeWithoutResult(status -> {
						negotiate(proposalId, "PENDING");
						inserted.countDown();
						await(commit);
					}));
			await(inserted);

			CompletableFuture<MvcTestResult> close = CompletableFuture
					.supplyAsync(() -> changeStatus(volunteerToken, "/proposals/" + proposalId, "CLOSED"));
			Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
					select exists (select 1 from pg_stat_activity where wait_event_type = 'Lock'
					               and query like 'select id from proposals%')
					""").query(Boolean.class).single());
			commit.countDown();

			assertProblem(close.get(10, TimeUnit.SECONDS), HttpStatus.CONFLICT, "ATTACHMENT_IN_USE");
			matching.get(10, TimeUnit.SECONDS);
		}

		/** Phần Phase 2 sẽ gọi khi Negotiate được ký hoặc hủy (BR22). */
		@Test
		void systemClosesProposalInsideCallersTransaction() {
			long proposalId = proposal();

			transactions.executeWithoutResult(status -> closing.closeProposal(proposalId));
			transactions.executeWithoutResult(status -> closing.closeProposal(proposalId));

			assertStatus(get(null, "/proposals/" + proposalId), "CLOSED");
			assertThatThrownBy(() -> closing.closeProposal(proposalId))
					.isInstanceOf(IllegalTransactionStateException.class);
		}

	}

	@Nested
	class Access {

		@Test
		void onlyOwnerWrites() {
			String path = "/proposals/" + proposal();
			String other = api.token(accounts.account("VOLUNTEER"));

			assertProblem(put(other, path, proposalJson("B", null)), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(changeStatus(other, path, "CLOSED"), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(delete(other, path), HttpStatus.FORBIDDEN, "FORBIDDEN");
			String packagePath = "/packages/" + cashPackage();
			String otherSponsor = api.token(accounts.account("SPONSOR"));
			assertProblem(put(otherSponsor, packagePath, cashJson(1)), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(changeStatus(otherSponsor, packagePath, "CLOSED"), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(delete(otherSponsor, packagePath), HttpStatus.FORBIDDEN, "FORBIDDEN");
		}

		@Test
		void checksRoleLoginAndAccountStatus() {
			assertProblem(post(sponsorToken, "/proposals", proposalJson("A", null)), HttpStatus.FORBIDDEN,
					"FORBIDDEN");
			assertProblem(post(volunteerToken, "/packages", cashJson(1)), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(post(null, "/proposals", proposalJson("A", null)), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
			accounts.setStatus(volunteer.id(), "BLOCKED");
			assertProblem(post(volunteerToken, "/proposals", proposalJson("A", null)), HttpStatus.FORBIDDEN,
					"ACCOUNT_BLOCKED");
		}

		@Test
		void guestListsEverythingOfAnOrganization() {
			long first = proposal();
			long closed = proposal();
			long last = proposal();
			changeStatus(volunteerToken, "/proposals/" + closed, "CLOSED");
			String path = "/organizations/" + volunteer.id() + "/proposals";

			MvcTestResult page = get(null, path + "?size=2");
			assertThat(ids(page)).containsExactly(last, closed);
			assertThat(ApiClient.<List<String>>read(page, "$.content[*].status")).containsExactly("OPEN", "CLOSED");
			assertThat(ids(get(null, path + "?size=2&cursor=" + read(page, "$.nextCursor")))).containsExactly(first);

			long packageId = cashPackage();
			assertThat(ids(get(null, "/organizations/" + sponsor.id() + "/packages"))).containsExactly(packageId);
			assertThat(get(null, "/packages/" + packageId)).hasStatusOk();
		}

		@Test
		void listDependsOnOrganizationTypeAndVerifiedEmail() {
			assertThat(ids(get(null, "/organizations/" + volunteer.id() + "/packages"))).isEmpty();
			assertThat(ids(get(null, "/organizations/" + sponsor.id() + "/proposals"))).isEmpty();
			assertProblem(get(null, "/organizations/" + accounts.unverifiedAccount("VOLUNTEER").id() + "/proposals"),
					HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertProblem(get(null, "/organizations/999999/packages"), HttpStatus.NOT_FOUND, "NOT_FOUND");
		}

	}

	private long proposal() {
		return id(post(volunteerToken, "/proposals", proposalJson("Mùa hè xanh", null)));
	}

	private long cashPackage() {
		return id(post(sponsorToken, "/packages", cashJson(10_000_000)));
	}

	/** @param override thuộc tính JSON ghi đè; thuộc tính trùng tên thì giá trị sau được dùng */
	private String proposalJson(String name, String override) {
		return """
				{"name": "%s", "fieldIds": [%d], "startDate": "2027-07-01", "participantCount": 10%s}"""
				.formatted(name, field, override != null ? ", " + override : "");
	}

	private String packageJson(String content) {
		return "{\"name\": \"Gói\", \"fieldIds\": [%d], %s}".formatted(field, content);
	}

	private String cashJson(long amount) {
		return packageJson("""
				"type": "CASH", "cashAmount": %d, "customFields": [{"label": "A", "value": "1"}]""".formatted(amount));
	}

	private String goodsJson(String items) {
		return packageJson("\"type\": \"IN_KIND\", \"items\": [" + items + "]");
	}

	private long publish(long proposalId) {
		return id(post(volunteerToken, "/posts", """
				{"caption": "A", "visibility": "PUBLIC", "proposalId": %d}""".formatted(proposalId)));
	}

	private long negotiate(long proposalId, String status) {
		long conversation = jdbc.sql("insert into conversations (type) values ('NEGOTIATE') returning id")
				.query(Long.class).single();
		return jdbc.sql("""
				insert into negotiates (conversation_id, proposal_id, volunteer_portfolio_id, sponsor_portfolio_id, status)
				select ?, p.id, p.volunteer_portfolio_id, s.id, cast(? as negotiate_status)
				from proposals p, sponsor_portfolios s where p.id = ? and s.account_id = ? returning id
				""").params(conversation, status, proposalId, sponsor.id()).query(Long.class).single();
	}

	private void checklistItem(long negotiateId, long packageId, long itemId) {
		jdbc.sql("""
				insert into checklist_items (negotiate_id, type, description, source_package_id, source_package_item_id)
				values (?, 'IN_KIND', 'Hiện vật', ?, ?)
				""").params(negotiateId, packageId, itemId).update();
	}

	private void presentSession(Login owner, String status, Long proposalId, Long packageId) {
		long id = jdbc.sql("""
				insert into present_sessions (owner_account_id, caption, proposal_id, status, live_input_id, end_reason)
				values (:owner, 'Live', cast(:proposalId as bigint), cast(:status as present_status),
				        cast(gen_random_uuid() as text),
				        cast(case when :status = 'ENDED' then 'OWNER_ENDED' end as present_end_reason))
				returning id
				""").param("owner", owner.id()).param("proposalId", proposalId).param("status", status)
				.query(Long.class).single();
		if (packageId != null) {
			jdbc.sql("insert into present_session_packages (present_session_id, package_id) values (?, ?)")
					.params(id, packageId).update();
		}
	}

	private long fieldId(String name) {
		return jdbc.sql("select id from fields where name = ?").param(name).query(Long.class).single();
	}

	private MvcTestResult get(String token, String path) {
		return api.call(HttpMethod.GET, path, token, null);
	}

	private MvcTestResult post(String token, String path, String json) {
		return api.call(HttpMethod.POST, path, token, json);
	}

	private MvcTestResult put(String token, String path, String json) {
		return api.call(HttpMethod.PUT, path, token, json);
	}

	private MvcTestResult delete(String token, String path) {
		return api.call(HttpMethod.DELETE, path, token, null);
	}

	private MvcTestResult changeStatus(String token, String path, String status) {
		return put(token, path + "/status", "{\"status\": \"%s\"}".formatted(status));
	}

	private static void assertStatus(MvcTestResult result, String status) {
		assertThat(result).hasStatusOk().bodyJson()
				.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo(status));
	}

	private static long id(MvcTestResult result) {
		assertThat(result).hasStatus2xxSuccessful();
		return ApiClient.<Number>read(result, "$.id").longValue();
	}

	private static List<Long> ids(MvcTestResult result) {
		assertThat(result).hasStatusOk();
		return ApiClient.<List<Number>>read(result, "$.content[*].id").stream().map(Number::longValue).toList();
	}

	private static void await(CountDownLatch latch) {
		try {
			assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
		}
		catch (InterruptedException ex) {
			throw new IllegalStateException(ex);
		}
	}

}

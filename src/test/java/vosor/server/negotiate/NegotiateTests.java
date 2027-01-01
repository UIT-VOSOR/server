package vosor.server.negotiate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import vosor.server.common.FileStorage.UploadTicket;
import vosor.server.common.storage.InMemoryObjectStore;
import vosor.server.marketplace.MarketplaceFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;
import static vosor.server.marketplace.MarketplaceFixtures.id;
import static vosor.server.marketplace.MarketplaceFixtures.ids;

/** Vòng đời Negotiate, hạn hoàn tất, hợp đồng bản mềm, chọn Hủy, lịch sử tài trợ (#37–#41). */
@AccountApiTest
class NegotiateTests {

	private static final byte[] PDF = "%PDF-1.7 hợp đồng".getBytes(StandardCharsets.UTF_8);

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	InMemoryObjectStore store;

	@Autowired
	ApplicationEvents events;

	ApiClient api;

	AccountFixtures accounts;

	MarketplaceFixtures market;

	Login volunteer;

	String volunteerToken;

	Login sponsor;

	String sponsorToken;

	long proposal;

	long negotiate;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		market = new MarketplaceFixtures(jdbc, api);
		volunteer = accounts.account("VOLUNTEER");
		volunteerToken = api.token(volunteer);
		sponsor = accounts.account("SPONSOR");
		sponsorToken = api.token(sponsor);
		proposal = market.proposal(volunteer, "Mùa hè xanh");
		negotiate = market.negotiate(volunteerToken, proposal, sponsor, sponsorToken);
	}

	/** Mọi API ghi: chỉ hai bên, không bị chặn, và chỉ khi PENDING. */
	@Nested
	class WriteAccess {

		private final List<Callable<MvcTestResult>> sponsorWrites = List.of(() -> chooseCancel(sponsorToken, true),
				() -> setDeadline(sponsorToken, tomorrow()), () -> requestUpload(sponsorToken, "application/pdf", 10),
				() -> saveContract(sponsorToken, "bất kỳ", "a.pdf"));

		@ParameterizedTest
		@ValueSource(strings = { "SIGNED", "CANCEL", "COMPLETE" })
		void rejectedAfterPending(String status) throws Exception {
			setStatus(negotiate, status);

			for (Callable<MvcTestResult> write : sponsorWrites) {
				assertProblem(write.call(), HttpStatus.CONFLICT, "NEGOTIATE_NOT_PENDING");
			}
		}

		@Test
		void outsiderGetsNotFound() throws Exception {
			sponsorToken = api.token(accounts.account("SPONSOR"));

			for (Callable<MvcTestResult> write : sponsorWrites) {
				assertProblem(write.call(), HttpStatus.NOT_FOUND, "NOT_FOUND");
			}
			assertProblem(view(sponsorToken), HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertProblem(download(sponsorToken), HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertProblem(view(null), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
			assertThat(view(api.adminToken(accounts.admin()))).hasStatus(HttpStatus.FORBIDDEN);
		}

		@Test
		void blockedAccountIsRejected() throws Exception {
			accounts.setStatus(sponsor.id(), "BLOCKED");

			for (Callable<MvcTestResult> write : sponsorWrites) {
				assertProblem(write.call(), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
			}
		}

	}

	@Nested
	class Cancelling {

		@Test
		void choiceIsVisibleToPartnerAndReversible() {
			assertThat(chooseCancel(volunteerToken, true)).hasStatusOk();
			assertDecisions(view(volunteerToken), "PENDING", "CANCEL", "NONE");
			assertDecisions(view(sponsorToken), "PENDING", "NONE", "CANCEL");

			chooseCancel(volunteerToken, false);
			assertDecisions(chooseCancel(sponsorToken, true), "PENDING", "CANCEL", "NONE");
			assertThat(events.stream(NegotiateStatusChangedEvent.class)).isEmpty();
		}

		@Test
		void bothChoosingCancelsForever() {
			chooseCancel(volunteerToken, true);
			MvcTestResult cancelled = chooseCancel(sponsorToken, true);

			assertDecisions(cancelled, "CANCEL", "CANCEL", "CANCEL");
			assertThat(ApiClient.<String>read(cancelled, "$.cancelSource")).isEqualTo("BOTH_PARTIES");
			assertThat(ApiClient.<String>read(cancelled, "$.cancelledAt")).isNotNull();
			assertThat(events.stream(NegotiateStatusChangedEvent.class)).containsExactly(new NegotiateStatusChangedEvent(
					negotiate, proposal, NegotiateStatus.PENDING, NegotiateStatus.CANCEL));
			// BR32: cả hai chiều
			long cash = market.cashPackage(sponsor, "Gói bạc", 500_000);
			long sponsorPost = market.post(sponsorToken,
					MarketplaceFixtures.postJson("S", "PUBLIC", null, cash));
			long volunteerPost = market.post(volunteerToken,
					MarketplaceFixtures.postJson("V", "PUBLIC", proposal));
			assertProblem(market.apply(volunteerToken, "/posts/" + sponsorPost, proposal), HttpStatus.CONFLICT,
					"PAIR_CANCELLED");
			assertProblem(market.interest(sponsorToken, "/posts/" + volunteerPost, cash), HttpStatus.CONFLICT,
					"PAIR_CANCELLED");
		}

		@Test
		void partnerIsNotifiedOfEveryChangeButNotOfRepeats() {
			chooseCancel(volunteerToken, true);
			chooseCancel(volunteerToken, true);
			chooseCancel(volunteerToken, false);
			chooseCancel(volunteerToken, false);
			chooseCancel(volunteerToken, true);

			assertThat(events.stream(NegotiateDecisionChangedEvent.class)).hasSize(3);
			assertThat(awaitNotifications(sponsorToken, "PARTNER_DECISION", 3)).extracting(row -> row.get("title"))
					.containsExactlyInAnyOrder("Đối tác đã chọn Hủy trong Negotiate Mùa hè xanh",
							"Đối tác đã bỏ chọn Hủy trong Negotiate Mùa hè xanh",
							"Đối tác đã chọn Hủy trong Negotiate Mùa hè xanh");
			assertThat(awaitNotifications(sponsorToken, "PARTNER_DECISION", 3).getFirst())
					.containsEntry("refType", "NEGOTIATE").containsEntry("refId", (int) negotiate);
			assertThat(awaitNotifications(volunteerToken, "PARTNER_DECISION", 0)).isEmpty();
		}

		@Test
		void unselectingCancelKeepsSignChoice() {
			jdbc.sql("update negotiates set volunteer_decision = 1 where id = ?").param(negotiate).update();

			assertDecisions(chooseCancel(volunteerToken, false), "PENDING", "SIGN", "NONE");
			assertDecisions(chooseCancel(volunteerToken, true), "PENDING", "CANCEL", "NONE");
		}

		@Test
		void choiceIsRequired() {
			assertProblem(put(volunteerToken, "/cancel-choice", "{}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		}

		@Test
		void proposalStaysOpenWithoutSignedNegotiate() {
			cancel(negotiate);

			assertThat(proposalStatus()).isEqualTo("OPEN");
		}

		@ParameterizedTest
		@ValueSource(strings = { "SIGNED", "COMPLETE" })
		void lastPendingCancelledClosesProposalWhenAnotherWasSigned(String status) {
			setStatus(otherNegotiate(accounts.account("SPONSOR")), status);
			Login third = accounts.account("SPONSOR");
			long stillPending = otherNegotiate(third);

			cancel(negotiate);
			assertThat(proposalStatus()).isEqualTo("OPEN");

			sponsorToken = api.token(third);
			cancel(stillPending);
			assertThat(proposalStatus()).isEqualTo("CLOSED");
		}

		@RepeatedTest(3)
		void bothPartiesChoosingTogetherCancelOnce() throws Exception {
			List<MvcTestResult> results = runTogether(
					List.of(() -> chooseCancel(volunteerToken, true), () -> chooseCancel(sponsorToken, true)));

			assertThat(results).allSatisfy(result -> assertThat(result).hasStatusOk());
			assertDecisions(view(volunteerToken), "CANCEL", "CANCEL", "CANCEL");
		}

		/** Hai Negotiate PENDING cuối cùng hủy cùng lúc: đúng một bên phải thấy điều kiện BR22 đã đủ. */
		@RepeatedTest(5)
		void lastTwoPendingCancelledTogetherStillCloseProposal() throws Exception {
			setStatus(otherNegotiate(accounts.account("SPONSOR")), "SIGNED");
			Login other = accounts.account("SPONSOR");
			String otherToken = api.token(other);
			long otherNegotiate = otherNegotiate(other);
			jdbc.sql("update negotiates set volunteer_decision = -1 where id in (?, ?)")
					.params(negotiate, otherNegotiate).update();

			List<MvcTestResult> results = runTogether(List.of(() -> chooseCancel(sponsorToken, true),
					() -> api.call(HttpMethod.PUT, "/negotiates/" + otherNegotiate + "/cancel-choice", otherToken,
							"{\"selected\": true}")));

			assertThat(results).allSatisfy(
					result -> assertThat(ApiClient.<String>read(result, "$.status")).isEqualTo("CANCEL"));

			assertThat(proposalStatus()).isEqualTo("CLOSED");
		}

	}

	@Nested
	class Deadline {

		@Test
		void sponsorSetsAndBothSee() {
			assertThat(setDeadline(sponsorToken, tomorrow())).hasStatusOk();
			setDeadline(sponsorToken, tomorrow());

			for (String token : List.of(volunteerToken, sponsorToken)) {
				assertThat(ApiClient.<String>read(view(token), "$.completionDeadline"))
						.isEqualTo(tomorrow().toString());
			}
			// Lưu lại đúng ngày cũ thì không báo thêm
			assertThat(events.stream(NegotiateUpdatedEvent.class)).hasSize(1);
			assertThat(awaitNotifications(volunteerToken, "NEGOTIATE_UPDATE", 1).getFirst())
					.containsEntry("title", "Sponsor đã đặt hạn hoàn tất cho Negotiate Mùa hè xanh")
					.containsEntry("refType", "NEGOTIATE").containsEntry("refId", (int) negotiate);
		}

		@Test
		void volunteerCannotSet() {
			assertProblem(setDeadline(volunteerToken, tomorrow()), HttpStatus.FORBIDDEN, "FORBIDDEN");
		}

		@Test
		void mustBeAfterToday() {
			assertProblem(setDeadline(sponsorToken, tomorrow().minusDays(1)), HttpStatus.BAD_REQUEST,
					"INVALID_COMPLETION_DEADLINE");
			assertProblem(setDeadline(sponsorToken, LocalDate.MAX), HttpStatus.BAD_REQUEST,
					"INVALID_COMPLETION_DEADLINE");
			assertProblem(put(sponsorToken, "/completion-deadline", "{}"), HttpStatus.BAD_REQUEST,
					"VALIDATION_FAILED");
		}

	}

	@Nested
	class Contract {

		@Test
		void newerFileReplacesOlderAndKeepsDecisions() {
			chooseCancel(volunteerToken, true);
			assertThat(saveContract(volunteerToken, upload(volunteerToken, PDF), "Bản 1.pdf")).hasStatusOk();
			String firstKey = contractKey();

			MvcTestResult saved = saveContract(sponsorToken, upload(sponsorToken, PDF), "Bản 2");

			assertThat(ApiClient.<Map<String, Object>>read(saved, "$.contract")).containsEntry("fileName", "Bản 2.pdf")
					.containsEntry("uploadedByAccountId", (int) sponsor.id());
			assertDecisions(saved, "PENDING", "NONE", "CANCEL");
			assertThat(store.contains(firstKey)).isFalse();
			assertThat(store.contains(contractKey())).isTrue();
			assertThat(awaitNotifications(volunteerToken, "NEGOTIATE_UPDATE", 1).getFirst()).containsEntry("title",
					"Hợp đồng bản mềm của Negotiate Mùa hè xanh đã được cập nhật");
		}

		@Test
		void bothPartiesDownloadInAnyStatus() {
			assertProblem(download(volunteerToken), HttpStatus.NOT_FOUND, "NOT_FOUND");
			saveContract(volunteerToken, upload(volunteerToken, PDF), "Hợp đồng.pdf");
			setStatus(negotiate, "COMPLETE");

			for (String token : List.of(volunteerToken, sponsorToken)) {
				assertThat(ApiClient.<String>read(download(token), "$.url")).contains(contractKey())
						.contains("method=GET");
			}
		}

		@Test
		void rejectsWrongTypeSizeContentAndForeignUpload() {
			assertProblem(requestUpload(volunteerToken, "image/png", 10), HttpStatus.BAD_REQUEST, "INVALID_FILE");
			assertProblem(requestUpload(volunteerToken, "application/pdf", 10 * 1024 * 1024 + 1),
					HttpStatus.BAD_REQUEST, "INVALID_FILE");
			assertProblem(saveContract(volunteerToken, upload(volunteerToken, "MZ".getBytes(StandardCharsets.UTF_8)),
					"a.pdf"), HttpStatus.BAD_REQUEST, "INVALID_FILE");
			assertProblem(saveContract(volunteerToken, upload(sponsorToken, PDF), "a.pdf"), HttpStatus.BAD_REQUEST,
					"UPLOAD_NOT_FOUND");
			assertProblem(saveContract(volunteerToken, "a", " "), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			assertThat(ApiClient.<Object>read(view(volunteerToken), "$.contract")).isNull();
		}

	}

	@Nested
	class History {

		@Test
		void filtersByStatusAndPages() {
			long second = market.negotiate(volunteerToken, market.proposal(volunteer, "Hai"), sponsor, sponsorToken);
			long third = market.negotiate(volunteerToken, market.proposal(volunteer, "Ba"), sponsor, sponsorToken);
			setStatus(second, "SIGNED");
			// Negotiate của tổ chức khác không lẫn vào
			otherNegotiate(accounts.account("SPONSOR"));

			MvcTestResult first = list(sponsorToken, "?size=2");
			assertThat(ids(first, "$.content[*].id")).containsExactly(third, second);
			assertThat(ids(list(sponsorToken, "?size=2&cursor=" + ApiClient.<String>read(first, "$.nextCursor")),
					"$.content[*].id")).containsExactly(negotiate);
			assertThat(ids(list(sponsorToken, "?status=SIGNED"), "$.content[*].id")).containsExactly(second);
			MvcTestResult pending = list(sponsorToken, "?status=PENDING&size=1");
			assertThat(ids(pending, "$.content[*].id")).containsExactly(third);
			assertThat(ids(list(sponsorToken, "?status=PENDING&size=1&cursor="
					+ ApiClient.<String>read(pending, "$.nextCursor")), "$.content[*].id")).containsExactly(negotiate);
			assertThat(ids(list(volunteerToken, ""), "$.content[*].id")).hasSize(4);
			assertThat(ids(list(api.token(accounts.account("SPONSOR")), ""), "$.content[*].id")).isEmpty();
			assertThat(list(sponsorToken, "?status=ABC")).hasStatus(HttpStatus.BAD_REQUEST);
		}

		@Test
		void showsPartnerProposalPackagesChecklistAndLatestPayment() {
			long cash = market.cashPackage(sponsor, "Gói kim cương", 2_000_000);
			jdbc.sql("insert into negotiate_packages (negotiate_id, package_id, selected_by) values (?, ?, ?)")
					.params(negotiate, cash, sponsor.id()).update();
			long goods = checklistItem("IN_KIND", "Nước suối", null, 200, 2);
			long money = checklistItem("CASH", "Tài trợ đợt 1", 2_000_000L, null, 1);
			payment(money, "EXPIRED", "2 hours");
			payment(money, "PAID", "1 hour");

			for (MvcTestResult result : List.of(view(volunteerToken), list(volunteerToken, ""))) {
				String root = ApiClient.<Map<String, Object>>read(result, "$").containsKey("content") ? "$.content[0]"
						: "$";
				assertThat(id(result, root + ".partner.accountId")).isEqualTo(sponsor.id());
				assertThat(ApiClient.<Map<String, Object>>read(result, root + ".proposal"))
						.containsEntry("id", (int) proposal).containsEntry("name", "Mùa hè xanh");
				assertThat(ApiClient.<List<Map<String, Object>>>read(result, root + ".packages")).singleElement()
						.satisfies(item -> assertThat(item).containsEntry("id", (int) cash)
								.containsEntry("type", "CASH").containsEntry("cashAmount", 2_000_000));
				assertThat(ids(result, root + ".checklist[*].id")).containsExactly(money, goods);
				assertThat(ApiClient.<Map<String, Object>>read(result, root + ".checklist[0]"))
						.containsEntry("amount", 2_000_000).containsEntry("paymentStatus", "PAID")
						.doesNotContainEntry("paidAt", null);
				assertThat(ApiClient.<Map<String, Object>>read(result, root + ".checklist[1]"))
						.containsEntry("quantity", 200).containsEntry("received", false)
						.containsEntry("paymentStatus", null);
			}
			assertThat(id(view(sponsorToken), "$.partner.accountId")).isEqualTo(volunteer.id());
		}

		private long checklistItem(String type, String description, Long amount, Integer quantity, int order) {
			return jdbc.sql("""
					insert into checklist_items (negotiate_id, type, description, amount, quantity, sort_order)
					values (?, cast(? as checklist_item_type), ?, cast(? as numeric), cast(? as integer), ?)
					returning id
					""").params(negotiate, type, description, amount, quantity, order).query(Long.class).single();
		}

		private void payment(long item, String status, String age) {
			jdbc.sql("""
					insert into payment_orders (negotiate_id, checklist_item_id, amount, status, app_trans_id,
					                            recipient_snapshot, expires_at, paid_at, created_at)
					values (:negotiate, :item, 2000000, cast(:status as payment_order_status),
					        left(cast(gen_random_uuid() as text), 40), cast('{}' as jsonb), now(),
					        case when :status = 'PAID' then now() end, now() - cast(:age as interval))
					""").param("negotiate", negotiate).param("item", item).param("status", status).param("age", age)
					.update();
		}

	}

	// --- Hỗ trợ ---

	private static LocalDate tomorrow() {
		return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1);
	}

	private long otherNegotiate(Login otherSponsor) {
		return market.negotiate(volunteerToken, proposal, otherSponsor, api.token(otherSponsor));
	}

	private void cancel(long negotiateId) {
		for (String token : List.of(volunteerToken, sponsorToken)) {
			assertThat(api.call(HttpMethod.PUT, "/negotiates/" + negotiateId + "/cancel-choice", token,
					"{\"selected\": true}")).hasStatusOk();
		}
	}

	private MvcTestResult chooseCancel(String token, boolean selected) {
		return put(token, "/cancel-choice", "{\"selected\": %s}".formatted(selected));
	}

	private MvcTestResult setDeadline(String token, LocalDate deadline) {
		return put(token, "/completion-deadline", "{\"completionDeadline\": \"%s\"}".formatted(deadline));
	}

	private MvcTestResult requestUpload(String token, String contentType, long size) {
		return api.call(HttpMethod.POST, "/negotiates/" + negotiate + "/contract-uploads", token,
				"{\"contentType\": \"%s\", \"size\": %d}".formatted(contentType, size));
	}

	private String upload(String token, byte[] content) {
		String key = read(requestUpload(token, "application/pdf", content.length), "$.uploadKey");
		store.upload(new UploadTicket(key, URI.create("https://storage.test"), "application/pdf", Instant.now()),
				content);
		return key;
	}

	private MvcTestResult saveContract(String token, String uploadKey, String fileName) {
		return put(token, "/contract",
				"{\"uploadKey\": \"%s\", \"fileName\": \"%s\"}".formatted(uploadKey, fileName));
	}

	private MvcTestResult download(String token) {
		return api.call(HttpMethod.GET, "/negotiates/" + negotiate + "/contract", token, null);
	}

	private MvcTestResult view(String token) {
		return api.call(HttpMethod.GET, "/negotiates/" + negotiate, token, null);
	}

	private MvcTestResult list(String token, String query) {
		return api.call(HttpMethod.GET, "/me/negotiates" + query, token, null);
	}

	private MvcTestResult put(String token, String path, String json) {
		return api.call(HttpMethod.PUT, "/negotiates/" + negotiate + path, token, json);
	}

	private void setStatus(long negotiateId, String status) {
		jdbc.sql("update negotiates set status = cast(? as negotiate_status) where id = ?").params(status, negotiateId)
				.update();
	}

	private String proposalStatus() {
		return jdbc.sql("select status from proposals where id = ?").param(proposal).query(String.class).single();
	}

	private String contractKey() {
		return jdbc.sql("select file_url from contract_drafts where negotiate_id = ?").param(negotiate)
				.query(String.class).single();
	}

	private static void assertDecisions(MvcTestResult result, String status, String mine, String partner) {
		assertThat(ApiClient.<Map<String, Object>>read(result, "$")).containsEntry("status", status)
				.containsEntry("myDecision", mine).containsEntry("partnerDecision", partner);
	}

	/** Chờ mọi sự kiện của negotiate được xử lý xong rồi mới đếm, để thấy cả thông báo thừa. */
	private List<Map<String, Object>> awaitNotifications(String token, String type, int count) {
		await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
				select count(*) from event_publication
				where completion_date is null and event_type like 'vosor.server.negotiate.%'
				""").query(Long.class).single() == 0);
		List<Map<String, Object>> found = read(api.call(HttpMethod.GET, "/me/notifications", token, null),
				"$.content[?(@.type == '" + type + "')]");
		assertThat(found).hasSize(count);
		return found;
	}

	private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(tasks.size())) {
			List<T> results = new ArrayList<>();
			for (Future<T> result : executor.invokeAll(tasks)) {
				results.add(result.get());
			}
			return results;
		}
	}

}

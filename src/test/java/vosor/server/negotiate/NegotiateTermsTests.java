package vosor.server.negotiate;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountApiTest;
import vosor.server.account.AccountFixtures;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.ApiClient;
import vosor.server.marketplace.MarketplaceFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;
import static vosor.server.marketplace.MarketplaceFixtures.id;
import static vosor.server.marketplace.MarketplaceFixtures.ids;

/** Chọn Ký, checklist, người nhận tiền, chọn Package (#80–#83), tick hiện vật (#65). */
@AccountApiTest
class NegotiateTermsTests {

	private static final String CASH = "{\"type\": \"CASH\", \"description\": \"Đợt 1\", \"amount\": 2000000}";

	private static final String GOODS = """
			{"type": "IN_KIND", "description": "Nước suối", "quantity": 200, "unit": "chai"}""";

	private static final String RECIPIENT = """
			{"bankName": "Vietcombank", "accountNumber": "0123456789", "accountHolderName": "Nguyễn Văn A"}""";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TransactionTemplate transactions;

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

	@Test
	void outsiderAndBlockedAccountAreRejected() throws Exception {
		String outsider = api.token(accounts.account("VOLUNTEER"));
		accounts.setStatus(volunteer.id(), "BLOCKED");
		for (String[] call : new String[][] { { "PUT", "/sign-choice", "{\"selected\": true}" },
				{ "POST", "/checklist-items", CASH }, { "PUT", "/checklist-items/1", CASH },
				{ "DELETE", "/checklist-items/1", null }, { "PUT", "/packages", "{\"packageIds\": []}" },
				{ "PUT", "/payment-recipient", RECIPIENT } }) {
			assertProblem(call(HttpMethod.valueOf(call[0]), call[1], outsider, call[2]), HttpStatus.NOT_FOUND,
					"NOT_FOUND");
			assertProblem(call(HttpMethod.valueOf(call[0]), call[1], volunteerToken, call[2]), HttpStatus.FORBIDDEN,
					"ACCOUNT_BLOCKED");
		}
	}

	@Nested
	class Signing {

		@Test
		void bothChoosingSignsAndClosesProposal() {
			makeSignable();

			assertDecisions(sign(volunteerToken, true), "PENDING", "SIGN", "NONE");
			MvcTestResult signed = sign(sponsorToken, true);

			assertDecisions(signed, "SIGNED", "SIGN", "SIGN");
			assertThat(ApiClient.<String>read(signed, "$.signedAt")).isNotNull();
			assertThat(ApiClient.<String>read(signed, "$.proposal.status")).isEqualTo("CLOSED");
			assertThat(events.stream(NegotiateStatusChangedEvent.class)).containsExactly(new NegotiateStatusChangedEvent(
					negotiate, proposal, NegotiateStatus.PENDING, NegotiateStatus.SIGNED));
			assertProblem(sign(sponsorToken, false), HttpStatus.CONFLICT, "NEGOTIATE_NOT_PENDING");
		}

		@Test
		void proposalStaysOpenWhileAnotherNegotiateIsPending() {
			Login other = accounts.account("SPONSOR");
			market.negotiate(volunteerToken, proposal, other, api.token(other));
			makeSignable();
			sign(volunteerToken, true);

			assertThat(ApiClient.<String>read(sign(sponsorToken, true), "$.proposal.status")).isEqualTo("OPEN");
		}

		/** Bên đầu chọn Ký không cần điều kiện; bên thứ hai bị từ chối và không đổi gì. */
		@Test
		void secondSignNeedsDeadlineAndChecklist() {
			assertThat(sign(volunteerToken, true)).hasStatusOk();
			assertRejected();

			jdbc.sql("update negotiates set completion_deadline = ? where id = ?").params(today(), negotiate).update();
			assertRejected();

			insertItem("CASH", false);
			jdbc.sql("update negotiates set completion_deadline = ? where id = ?")
					.params(today().minusDays(1), negotiate).update();
			assertRejected();

			// Hạn đúng hôm nay là chưa qua
			jdbc.sql("update negotiates set completion_deadline = ? where id = ?").params(today(), negotiate).update();
			assertDecisions(sign(sponsorToken, true), "SIGNED", "SIGN", "SIGN");
		}

		private void assertRejected() {
			assertProblem(sign(sponsorToken, true), HttpStatus.CONFLICT, "SIGN_CONDITIONS_NOT_MET");
			assertDecisions(view(sponsorToken), "PENDING", "NONE", "SIGN");
			assertThat(events.stream(NegotiateDecisionChangedEvent.class)).hasSize(1);
		}

		@Test
		void partnerIsNotifiedOfSignChoice() {
			sign(volunteerToken, true);
			sign(volunteerToken, true);
			sign(volunteerToken, false);
			// Đang không chọn Ký thì bỏ chọn không đổi gì, kể cả khi đang chọn Hủy
			put(volunteerToken, "/cancel-choice", "{\"selected\": true}");
			assertDecisions(sign(volunteerToken, false), "PENDING", "CANCEL", "NONE");

			assertThat(notifications(sponsorToken, "PARTNER_DECISION")).containsExactlyInAnyOrder(
					"Đối tác đã chọn Ký trong Negotiate Mùa hè xanh",
					"Đối tác đã bỏ chọn Ký trong Negotiate Mùa hè xanh",
					"Đối tác đã chọn Hủy trong Negotiate Mùa hè xanh");
		}

		@Test
		void changedDeadlineUndoesSign() {
			setDeadline(today().plusDays(5));
			sign(volunteerToken, true);

			setDeadline(today().plusDays(5));
			assertDecisions(view(volunteerToken), "PENDING", "SIGN", "NONE");
			setDeadline(today().plusDays(6));
			assertDecisions(view(volunteerToken), "PENDING", "NONE", "NONE");
		}

		/** Sửa checklist cùng lúc với lần Ký thứ hai: hoặc Ký trước, hoặc lựa chọn Ký kia bị hoàn tác. */
		@RepeatedTest(5)
		void signNeverCombinesWithConcurrentlyRemovedItem() throws Exception {
			setDeadline(today().plusDays(5));
			long item = addItem(volunteerToken, CASH);
			sign(volunteerToken, true);

			List<MvcTestResult> results = runTogether(
					List.of(() -> sign(sponsorToken, true), () -> remove(volunteerToken, item)));

			boolean signed = "SIGNED".equals(read(view(volunteerToken), "$.status"));
			assertThat(results.get(0)).hasStatusOk();
			assertThat(results.get(1)).hasStatus(signed ? HttpStatus.CONFLICT : HttpStatus.OK);
			assertThat(ids(view(volunteerToken), "$.checklist[*].id")).hasSize(signed ? 1 : 0);
		}

		/** Hai Negotiate cuối cùng của Proposal ký cùng lúc: không deadlock, Proposal được đóng. */
		@RepeatedTest(3)
		void lastTwoPendingSignedTogetherCloseProposal() throws Exception {
			Login other = accounts.account("SPONSOR");
			String otherToken = api.token(other);
			long otherNegotiate = market.negotiate(volunteerToken, proposal, other, otherToken);
			makeSignable();
			sign(volunteerToken, true);
			jdbc.sql("""
					update negotiates set volunteer_decision = 1, completion_deadline = ? where id = ?
					""").params(today().plusDays(5), otherNegotiate).update();
			jdbc.sql("insert into checklist_items (negotiate_id, type, description, amount) values (?, 'CASH', 'A', 1)")
					.param(otherNegotiate).update();

			List<MvcTestResult> results = runTogether(List.of(() -> sign(sponsorToken, true),
					() -> api.call(HttpMethod.PUT, "/negotiates/" + otherNegotiate + "/sign-choice", otherToken,
							"{\"selected\": true}")));

			assertThat(results).allSatisfy(
					result -> assertThat(ApiClient.<String>read(result, "$.status")).isEqualTo("SIGNED"));
			assertThat(ApiClient.<String>read(view(volunteerToken), "$.proposal.status")).isEqualTo("CLOSED");
		}

	}

	@Nested
	class Checklist {

		@Test
		void bothPartiesAddUpdateAndRemove() {
			long cash = addItem(volunteerToken, CASH);
			long goods = addItem(sponsorToken, GOODS);

			MvcTestResult updated = update(sponsorToken, cash,
					"{\"type\": \"CASH\", \"description\": \" Đợt 2 \", \"amount\": 200000000}");
			assertThat(ApiClient.<List<Map<String, Object>>>read(updated, "$.checklist")).satisfiesExactly(
					item -> assertThat(item).containsEntry("description", "Đợt 2").containsEntry("amount", 200_000_000),
					item -> assertThat(item).containsEntry("quantity", 200).containsEntry("unit", "chai")
							.containsEntry("amount", null).containsEntry("received", false));

			assertThat(ids(remove(volunteerToken, cash), "$.checklist[*].id")).containsExactly(goods);
			assertProblem(remove(volunteerToken, cash), HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertThat(notifications(volunteerToken, "NEGOTIATE_UPDATE")).hasSize(2)
					.containsOnly("Checklist tài trợ của Negotiate Mùa hè xanh đã được cập nhật");
			assertThat(notifications(sponsorToken, "NEGOTIATE_UPDATE")).hasSize(2);
		}

		@Test
		void validatesContent() {
			for (String json : List.of("{\"type\": \"CASH\", \"description\": \" \", \"amount\": 1}",
					"{\"type\": \"CASH\", \"description\": \"A\", \"amount\": 0}",
					"{\"type\": \"CASH\", \"description\": \"A\", \"amount\": 1.5}",
					"{\"type\": \"CASH\", \"description\": \"A\", \"amount\": 200000001}",
					"{\"type\": \"IN_KIND\", \"description\": \"A\", \"quantity\": 0}",
					"{\"type\": \"IN_KIND\", \"description\": \"" + "a".repeat(501) + "\", \"quantity\": 1}",
					"{\"description\": \"A\", \"quantity\": 1}")) {
				assertProblem(add(volunteerToken, json), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			}
			for (String json : List.of("{\"type\": \"CASH\", \"description\": \"A\"}",
					"{\"type\": \"CASH\", \"description\": \"A\", \"amount\": 1, \"quantity\": 1}",
					"{\"type\": \"IN_KIND\", \"description\": \"A\"}",
					"{\"type\": \"IN_KIND\", \"description\": \"A\", \"quantity\": 1, \"amount\": 1}")) {
				assertProblem(add(volunteerToken, json), HttpStatus.BAD_REQUEST, "CHECKLIST_VALUE_MISMATCH");
			}
			assertProblem(update(volunteerToken, addItem(volunteerToken, CASH), GOODS), HttpStatus.BAD_REQUEST,
					"CHECKLIST_TYPE_FIXED");
		}

		@Test
		void everyRealChangeUndoesSign() {
			long item = addItem(volunteerToken, CASH);
			sign(sponsorToken, true);

			update(volunteerToken, item, CASH);
			assertDecisions(view(sponsorToken), "PENDING", "SIGN", "NONE");
			update(volunteerToken, item, CASH.replace("2000000", "3000000"));
			assertDecisions(view(sponsorToken), "PENDING", "NONE", "NONE");
			sign(sponsorToken, true);
			add(volunteerToken, GOODS);
			assertDecisions(view(sponsorToken), "PENDING", "NONE", "NONE");
			sign(sponsorToken, true);
			remove(volunteerToken, item);
			assertDecisions(view(sponsorToken), "PENDING", "NONE", "NONE");
		}

		@Test
		void signedAllowsAddAndUpdateButNotRemove() {
			long item = addItem(volunteerToken, CASH);
			markSigned();

			assertThat(add(sponsorToken, GOODS)).hasStatus(HttpStatus.CREATED);
			assertDecisions(update(sponsorToken, item, CASH.replace("2000000", "3000000")), "SIGNED", "SIGN", "SIGN");
			assertProblem(remove(sponsorToken, item), HttpStatus.CONFLICT, "NEGOTIATE_NOT_PENDING");
		}

		@ParameterizedTest
		@ValueSource(strings = { "CANCEL", "COMPLETE" })
		void endedNegotiateIsReadOnly(String status) {
			long item = addItem(volunteerToken, CASH);
			setStatus(status);

			assertProblem(add(volunteerToken, CASH), HttpStatus.CONFLICT, "NEGOTIATE_CLOSED");
			assertProblem(update(volunteerToken, item, CASH), HttpStatus.CONFLICT, "NEGOTIATE_CLOSED");
			assertProblem(put(volunteerToken, "/payment-recipient", RECIPIENT), HttpStatus.CONFLICT,
					"NEGOTIATE_CLOSED");
		}

		@Test
		void fullyReceivedChecklistIsLocked() {
			long received = insertItem("IN_KIND", true);
			long waiting = insertItem("IN_KIND", false);
			markSigned();
			assertThat(add(volunteerToken, CASH)).hasStatus(HttpStatus.CREATED);

			jdbc.sql("update checklist_items set is_received = true where negotiate_id = ?").param(negotiate).update();

			assertProblem(add(volunteerToken, CASH), HttpStatus.CONFLICT, "CHECKLIST_LOCKED");
			assertProblem(update(volunteerToken, received, GOODS), HttpStatus.CONFLICT, "CHECKLIST_LOCKED");
			assertProblem(update(volunteerToken, waiting, GOODS), HttpStatus.CONFLICT, "CHECKLIST_LOCKED");
		}

		@ParameterizedTest
		@ValueSource(strings = { "PENDING", "PAID", "EXPIRED", "FAILED" })
		void itemInPaymentCannotChange(String paymentStatus) {
			long item = addItem(volunteerToken, CASH);
			add(volunteerToken, GOODS);
			jdbc.sql("""
					insert into payment_orders (negotiate_id, checklist_item_id, amount, status, app_trans_id,
					                            recipient_snapshot, expires_at)
					values (?, ?, 1, cast(? as payment_order_status), cast(gen_random_uuid() as text),
					        cast('{}' as jsonb), now())
					""").params(negotiate, item, paymentStatus).update();

			MvcTestResult updated = update(volunteerToken, item, CASH.replace("2000000", "3000000"));
			if (List.of("PENDING", "PAID").contains(paymentStatus)) {
				assertProblem(updated, HttpStatus.CONFLICT, "CHECKLIST_ITEM_IN_PAYMENT");
				assertProblem(remove(volunteerToken, item), HttpStatus.CONFLICT, "CHECKLIST_ITEM_IN_PAYMENT");
			}
			else {
				assertThat(updated).hasStatusOk();
				assertThat(remove(volunteerToken, item)).hasStatusOk();
			}
		}

		@Test
		void itemOfAnotherNegotiateIsNotFound() {
			long item = addItem(volunteerToken, CASH);
			negotiate = market.negotiate(volunteerToken, market.proposal(volunteer, "Khác"), sponsor, sponsorToken);

			assertProblem(update(volunteerToken, item, CASH), HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertProblem(remove(volunteerToken, item), HttpStatus.NOT_FOUND, "NOT_FOUND");
		}

	}

	@Nested
	class Receiving {

		@Test
		void tickingEveryItemLocksChecklistAndPublishesOnce() {
			long first = insertItem("IN_KIND", false);
			long last = insertItem("IN_KIND", false);
			markSigned();

			assertReceived(tick(first, true), first, true);
			assertReceived(tick(first, false), first, false);
			tick(first, true);
			assertThat(events.stream(ChecklistCompletedEvent.class)).isEmpty();

			assertThat(ApiClient.<String>read(tick(last, true), "$.status")).isEqualTo("SIGNED");
			assertThat(tick(last, true)).hasStatusOk();
			assertThat(events.stream(ChecklistCompletedEvent.class))
					.containsExactly(new ChecklistCompletedEvent(negotiate, proposal));
			assertProblem(tick(first, false), HttpStatus.CONFLICT, "CHECKLIST_LOCKED");
			assertProblem(add(sponsorToken, GOODS), HttpStatus.CONFLICT, "CHECKLIST_LOCKED");
		}

		private void assertReceived(MvcTestResult result, long item, boolean received) {
			assertThat(ApiClient.<List<Map<String, Object>>>read(result, "$.checklist[?(@.id == " + item + ")]"))
					.singleElement().satisfies(found -> {
						assertThat(found).containsEntry("received", received);
						assertThat(found.get("receivedAt") != null).isEqualTo(received);
					});
		}

		@Test
		void onlyVolunteerTicksGoodsOfSignedNegotiate() {
			long goods = insertItem("IN_KIND", false);
			long cash = insertItem("CASH", false);
			assertProblem(tick(goods, true), HttpStatus.CONFLICT, "NEGOTIATE_NOT_SIGNED");
			markSigned();

			String path = "/checklist-items/" + goods + "/received";
			assertProblem(put(sponsorToken, path, "{\"received\": true}"), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(put(api.token(accounts.account("VOLUNTEER")), path, "{\"received\": true}"),
					HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertProblem(put(volunteerToken, path, "{}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			assertProblem(tick(987_654_321L, true), HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertProblem(tick(cash, true), HttpStatus.BAD_REQUEST, "CHECKLIST_ITEM_NOT_IN_KIND");
			jdbc.sql("update checklist_items set is_received = true where id = ?").param(cash).update();
			assertProblem(tick(cash, false), HttpStatus.BAD_REQUEST, "CHECKLIST_ITEM_NOT_IN_KIND");
			accounts.setStatus(volunteer.id(), "BLOCKED");
			assertProblem(tick(goods, true), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
		}

		/** Hai mục cuối được tick cùng lúc: đúng một sự kiện mở Post-report. */
		@RepeatedTest(3)
		void lastTwoTickedTogetherPublishOnce() throws Exception {
			long first = insertItem("IN_KIND", false);
			long second = insertItem("IN_KIND", false);
			markSigned();

			List<MvcTestResult> results = runTogether(List.of(() -> tick(first, true), () -> tick(second, true)));
			assertThat(results).allSatisfy(result -> assertThat(result).hasStatusOk());

			assertProblem(tick(first, false), HttpStatus.CONFLICT, "CHECKLIST_LOCKED");
			assertThat(events.stream(ChecklistCompletedEvent.class)).hasSize(1);
		}

		private MvcTestResult tick(long item, boolean received) {
			return put(volunteerToken, "/checklist-items/" + item + "/received",
					"{\"received\": %s}".formatted(received));
		}

	}

	@Nested
	class Packages {

		@Test
		void selectionGeneratesChecklistOnceAndUndoesSign() {
			long cash = market.cashPackage(sponsor, "Gói bạc", 500_000);
			long goods = market.goodsPackage(sponsor, "Gói nước");
			sign(sponsorToken, true);

			MvcTestResult selected = select(volunteerToken, cash, goods);

			assertDecisions(selected, "PENDING", "NONE", "NONE");
			assertThat(ids(selected, "$.packages[*].id")).containsExactly(cash, goods);
			assertThat(ApiClient.<List<Map<String, Object>>>read(selected, "$.checklist")).satisfiesExactly(
					item -> assertThat(item).containsEntry("type", "CASH").containsEntry("description", "Gói bạc")
							.containsEntry("amount", 500_000),
					item -> assertThat(item).containsEntry("type", "IN_KIND").containsEntry("description", "Nước suối")
							.containsEntry("quantity", 200).containsEntry("unit", "chai"));
			assertThat(jdbc.sql("""
					select count(*) from checklist_items where negotiate_id = ? and created_by_account_id is null
					and source_package_id is not null and (type = 'CASH') = (source_package_item_id is null)
					""").param(negotiate).query(Long.class).single()).isEqualTo(2);

			// Checklist đã có mục: chỉ đổi danh sách Package, giữ bên chọn cũ và lựa chọn Ký
			sign(sponsorToken, true);
			long gold = market.cashPackage(sponsor, "Gói vàng 2", 900_000);
			MvcTestResult changed = select(sponsorToken, goods, gold);
			assertThat(ids(changed, "$.packages[*].id")).containsExactly(goods, gold);
			assertThat(ids(changed, "$.checklist[*].id")).isEqualTo(ids(selected, "$.checklist[*].id"));
			assertDecisions(changed, "PENDING", "SIGN", "NONE");
			assertThat(jdbc.sql("select selected_by from negotiate_packages where negotiate_id = ? order by package_id")
					.param(negotiate).query(Long.class).list()).containsExactly(volunteer.id(), sponsor.id());
			assertThat(ids(select(sponsorToken), "$.packages[*].id")).isEmpty();
		}

		@Test
		void onlyOpenPackagesOfThisSponsor() {
			long closed = market.cashPackage(sponsor, "Đã đóng", 1);
			market.setStatus("packages", closed, "CLOSED");
			long foreign = market.cashPackage(accounts.account("SPONSOR"), "Của người khác", 1);

			assertProblem(select(volunteerToken, closed), HttpStatus.CONFLICT, "ATTACHMENT_NOT_OPEN");
			assertProblem(select(volunteerToken, foreign), HttpStatus.BAD_REQUEST, "ATTACHMENT_NOT_FOUND");
			assertProblem(select(volunteerToken, 987_654_321L), HttpStatus.BAD_REQUEST, "ATTACHMENT_NOT_FOUND");
			assertProblem(put(volunteerToken, "/packages", "{}"), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			assertThat(ids(view(volunteerToken), "$.packages[*].id")).isEmpty();
			assertThat(ids(view(volunteerToken), "$.checklist[*].id")).isEmpty();
			markSigned();
			assertProblem(select(volunteerToken), HttpStatus.CONFLICT, "NEGOTIATE_NOT_PENDING");
		}

		@Test
		void selectedPackageCannotBeClosed() {
			long cash = market.cashPackage(sponsor, "Gói bạc", 500_000);
			select(volunteerToken, cash);

			assertProblem(api.call(HttpMethod.PUT, "/packages/" + cash + "/status", sponsorToken,
					"{\"status\": \"CLOSED\"}"), HttpStatus.CONFLICT, "ATTACHMENT_IN_USE");
		}

		/** Package đang được đóng trong giao dịch chưa commit: chọn Package phải chờ rồi thấy đã Closed. */
		@Test
		void selectionWaitsForConcurrentClosing() throws Exception {
			long cash = market.cashPackage(sponsor, "Gói bạc", 500_000);
			CompletableFuture<MvcTestResult> selection = transactions.execute(status -> {
				jdbc.sql("select id from packages where id = ? for update").param(cash).query(Long.class).single();
				market.setStatus("packages", cash, "CLOSED");
				CompletableFuture<MvcTestResult> waiting = CompletableFuture
						.supplyAsync(() -> select(volunteerToken, cash));
				await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
						select exists (select 1 from pg_stat_activity where wait_event_type = 'Lock'
						               and query like '%insert into negotiate_packages%'
						               and pid <> pg_backend_pid())
						""").query(Boolean.class).single());
				return waiting;
			});

			assertProblem(selection.get(10, TimeUnit.SECONDS), HttpStatus.CONFLICT, "ATTACHMENT_NOT_OPEN");
			assertThat(ids(view(volunteerToken), "$.packages[*].id")).isEmpty();
		}

	}

	@Nested
	class Recipient {

		@Test
		void volunteerSetsInPendingAndSigned() {
			assertThat(ApiClient.<Object>read(view(sponsorToken), "$.paymentRecipient")).isNull();
			assertThat(put(volunteerToken, "/payment-recipient", RECIPIENT)).hasStatusOk();
			put(volunteerToken, "/payment-recipient", RECIPIENT);
			markSigned();
			put(volunteerToken, "/payment-recipient", RECIPIENT.replace("Vietcombank", " BIDV "));

			assertThat(ApiClient.<Map<String, Object>>read(view(sponsorToken), "$.paymentRecipient"))
					.containsOnly(Map.entry("bankName", "BIDV"), Map.entry("accountNumber", "0123456789"),
							Map.entry("accountHolderName", "Nguyễn Văn A"));
			assertThat(notifications(sponsorToken, "NEGOTIATE_UPDATE")).hasSize(2)
					.containsOnly("Volunteer đã cập nhật thông tin nhận tiền cho Negotiate Mùa hè xanh");
		}

		@Test
		void requiredFieldsLengthsAndRole() {
			for (String json : List.of(RECIPIENT.replace("Vietcombank", " "), RECIPIENT.replace("0123456789", ""),
					RECIPIENT.replace("Nguyễn Văn A", ""), RECIPIENT.replace("0123456789", "1".repeat(51)))) {
				assertProblem(put(volunteerToken, "/payment-recipient", json), HttpStatus.BAD_REQUEST,
						"VALIDATION_FAILED");
			}
			assertProblem(put(sponsorToken, "/payment-recipient", RECIPIENT), HttpStatus.FORBIDDEN, "FORBIDDEN");
		}

	}

	// --- Hỗ trợ ---

	private static LocalDate today() {
		return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
	}

	private void makeSignable() {
		setDeadline(today().plusDays(5));
		addItem(volunteerToken, CASH);
	}

	private void markSigned() {
		jdbc.sql("""
				update negotiates set status = 'SIGNED', volunteer_decision = 1, sponsor_decision = 1 where id = ?
				""").param(negotiate).update();
	}

	private void setStatus(String status) {
		jdbc.sql("update negotiates set status = cast(? as negotiate_status) where id = ?").params(status, negotiate)
				.update();
	}

	private long insertItem(String type, boolean received) {
		return jdbc.sql("""
				insert into checklist_items (negotiate_id, type, description, amount, quantity, is_received)
				values (:id, cast(:type as checklist_item_type), 'Mục',
				        case when :type = 'CASH' then 1000 end, case when :type = 'IN_KIND' then 1 end, :received)
				returning id
				""").param("id", negotiate).param("type", type).param("received", received).query(Long.class).single();
	}

	private void setDeadline(LocalDate deadline) {
		assertThat(put(sponsorToken, "/completion-deadline", "{\"completionDeadline\": \"%s\"}".formatted(deadline)))
				.hasStatusOk();
	}

	private MvcTestResult sign(String token, boolean selected) {
		return put(token, "/sign-choice", "{\"selected\": %s}".formatted(selected));
	}

	private MvcTestResult add(String token, String json) {
		return call(HttpMethod.POST, "/checklist-items", token, json);
	}

	/** @return id của mục vừa thêm */
	private long addItem(String token, String json) {
		MvcTestResult result = add(token, json);
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return ids(result, "$.checklist[*].id").getLast();
	}

	private MvcTestResult update(String token, long item, String json) {
		return put(token, "/checklist-items/" + item, json);
	}

	private MvcTestResult remove(String token, long item) {
		return call(HttpMethod.DELETE, "/checklist-items/" + item, token, null);
	}

	private MvcTestResult select(String token, Long... packageIds) {
		return put(token, "/packages", "{\"packageIds\": %s}".formatted(List.of(packageIds)));
	}

	private MvcTestResult view(String token) {
		return call(HttpMethod.GET, "", token, null);
	}

	private MvcTestResult put(String token, String path, String json) {
		return call(HttpMethod.PUT, path, token, json);
	}

	private MvcTestResult call(HttpMethod method, String path, String token, String json) {
		return api.call(method, "/negotiates/" + negotiate + path, token, json);
	}

	private static void assertDecisions(MvcTestResult result, String status, String mine, String partner) {
		assertThat(ApiClient.<Map<String, Object>>read(result, "$")).containsEntry("status", status)
				.containsEntry("myDecision", mine).containsEntry("partnerDecision", partner);
	}

	/** Tiêu đề các thông báo, sau khi mọi sự kiện của negotiate đã được xử lý. */
	private List<String> notifications(String token, String type) {
		await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
				select count(*) from event_publication
				where completion_date is null and event_type like 'vosor.server.negotiate.%'
				""").query(Long.class).single() == 0);
		return read(api.call(HttpMethod.GET, "/me/notifications", token, null),
				"$.content[?(@.type == '" + type + "')].title");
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

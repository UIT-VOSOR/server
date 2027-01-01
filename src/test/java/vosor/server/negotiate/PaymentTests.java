package vosor.server.negotiate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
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
import vosor.server.common.PaymentGateway.OrderState;
import vosor.server.common.payment.FakePaymentConfiguration;
import vosor.server.common.payment.FakePaymentGateway;
import vosor.server.marketplace.MarketplaceFixtures;
import vosor.server.negotiate.application.PaymentService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;

/** Thanh toán khoản hiện kim (#64, UC30). */
@AccountApiTest
@Import(FakePaymentConfiguration.class)
class PaymentTests {

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	FakePaymentGateway gateway;

	@Autowired
	PaymentService payments;

	@Autowired
	ApplicationEvents events;

	ApiClient api;

	AccountFixtures accounts;

	Login volunteer;

	String volunteerToken;

	Login sponsor;

	String sponsorToken;

	long negotiate;

	long item;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		MarketplaceFixtures market = new MarketplaceFixtures(jdbc, api);
		volunteer = accounts.account("VOLUNTEER");
		volunteerToken = api.token(volunteer);
		sponsor = accounts.account("SPONSOR");
		sponsorToken = api.token(sponsor);
		negotiate = market.negotiate(volunteerToken, market.proposal(volunteer, "Mùa hè xanh"), sponsor, sponsorToken);
		item = insertItem("CASH");
		jdbc.sql("""
				update negotiates set status = 'SIGNED', volunteer_decision = 1, sponsor_decision = 1, bank_name = 'BIDV',
				       bank_account_number = '0123', account_holder_name = 'Nguyễn Văn A' where id = ?
				""").param(negotiate).update();
	}

	@AfterEach
	void reset() {
		gateway.down = false;
	}

	@Test
	void createsOrderOnceAndPaysByCallback() {
		insertItem("IN_KIND");
		MvcTestResult created = pay();

		assertThat(created).hasStatusOk();
		assertThat(ApiClient.<Map<String, Object>>read(created, "$")).containsEntry("status", "PENDING")
				.containsEntry("amount", 2_000_000).containsEntry("orderUrl", "https://zalopay.test/" + code());
		assertThat(code()).matches("\\d{6}_[0-9a-f]{32}");
		assertThat(jdbc.sql("""
				select concat(recipient_snapshot ->> 'bankName', recipient_snapshot ->> 'accountNumber',
				              recipient_snapshot ->> 'accountHolderName') from payment_orders where negotiate_id = ?
				""").param(negotiate).query(String.class).single()).isEqualTo("BIDV0123Nguyễn Văn A");
		assertThat(ApiClient.<Integer>read(pay(), "$.id")).isEqualTo(ApiClient.<Integer>read(created, "$.id"));
		assertThat(gateway.created).filteredOn(order -> order.orderCode().equals(code())).singleElement()
				.satisfies(order -> assertThat(order.timeToLive()).isEqualTo(Duration.ofMinutes(15)));

		String callback = FakePaymentGateway.callback(code(), 2_000_000, negotiate);
		assertCallback(callback, 1);
		assertCallback(callback, 1);

		assertItem("PAID", true);
		assertThat(callbacks()).containsExactly(true, true);
		assertThat(events.stream(PaymentReceivedEvent.class)).hasSize(1);
		assertThat(events.stream(ChecklistCompletedEvent.class)).isEmpty();
		assertThat(titles(volunteerToken)).containsExactly("Một khoản hiện kim của Negotiate Mùa hè xanh đã được thanh toán");
		assertThat(titles(sponsorToken)).containsExactly("Một khoản hiện kim của Negotiate Mùa hè xanh đã được thanh toán");
		assertProblem(pay(), HttpStatus.CONFLICT, "CHECKLIST_ITEM_PAID");
	}

	@Test
	void lastPaidItemCompletesChecklist() {
		pay();
		assertCallback(FakePaymentGateway.callback(code(), 2_000_000, negotiate), 1);

		assertThat(events.stream(ChecklistCompletedEvent.class)).singleElement()
				.satisfies(event -> assertThat(event.negotiateId()).isEqualTo(negotiate));
		assertThat(ApiClient.<String>read(view(), "$.status")).isEqualTo("SIGNED");
	}

	@Test
	void rejectsInvalidCallbacks() {
		pay();
		String valid = FakePaymentGateway.callback(code(), 2_000_000, negotiate);

		assertCallback(valid.replace("2000000", "1000000"), -1);
		assertCallback(FakePaymentGateway.callback(code(), 1_000_000, negotiate), -1);
		assertCallback(FakePaymentGateway.callback("261227_khong_co", 2_000_000, negotiate), -1);
		assertCallback("khong phai json \0", -1);
		assertCallback("x".repeat(100_000), -1);

		assertItem("PENDING", false);
		assertThat(callbacks()).containsExactly(true);
		assertThat(jdbc.sql("select max(length(raw_data)) from payment_callbacks").query(Integer.class).single())
				.isEqualTo(16 * 1024);
	}

	@Test
	void requiresWebSponsorAndPayableItem() {
		String path = "/negotiates/" + negotiate + "/checklist-items/" + item + "/payments";
		assertProblem(api.call(HttpMethod.POST, path, sponsorToken, null), HttpStatus.FORBIDDEN, "PAYMENT_WEB_ONLY");
		assertProblem(api.callFromBrowser(HttpMethod.POST, path, volunteerToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(api.callFromBrowser(HttpMethod.POST, path, api.token(accounts.account("SPONSOR"))),
				HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(pay(insertItem("IN_KIND")), HttpStatus.BAD_REQUEST, "CHECKLIST_ITEM_NOT_CASH");
		assertProblem(pay(987_654_321L), HttpStatus.NOT_FOUND, "NOT_FOUND");

		jdbc.sql("update negotiates set bank_name = null where id = ?").param(negotiate).update();
		assertProblem(pay(), HttpStatus.CONFLICT, "PAYMENT_RECIPIENT_MISSING");
		for (String status : List.of("PENDING", "CANCEL", "COMPLETE")) {
			setStatus(status);
			assertProblem(pay(), HttpStatus.CONFLICT, "NEGOTIATE_NOT_SIGNED");
		}
		accounts.setStatus(sponsor.id(), "BLOCKED");
		assertProblem(pay(), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
		assertThat(orderStatuses()).isEmpty();
	}

	@Test
	void failedCreationUnlocksItem() {
		gateway.down = true;
		assertProblem(pay(), HttpStatus.BAD_GATEWAY, "PAYMENT_ORDER_FAILED");
		assertItem("FAILED", false);

		gateway.down = false;
		assertThat(pay()).hasStatusOk();
		assertThat(orderStatuses()).containsExactly("FAILED", "PENDING");
	}

	@ParameterizedTest
	@CsvSource({ "UNPAID, EXPIRED", "EXPIRED, EXPIRED", "FAILED, FAILED", "PROCESSING, PENDING" })
	void reconcilesExpiredOrders(OrderState.Status state, String expected) {
		pay();
		gateway.setState(code(), state);
		payments.reconcileExpired();
		assertItem("PENDING", false);

		expire();
		payments.reconcileExpired();
		assertItem(expected, false);
	}

	@Test
	void reconcilesPaidOrderWithoutCallback() {
		pay();
		gateway.setPaid(code(), 2_000_000);
		expire();

		gateway.down = true;
		payments.reconcileExpired();
		assertItem("PENDING", false);
		assertProblem(pay(), HttpStatus.CONFLICT, "PAYMENT_PROCESSING");

		// Cổng hoạt động lại: nhấn Thanh toán cho đơn cũ hóa ra đã trả thì không tạo đơn mới
		gateway.down = false;
		assertThat(ApiClient.<String>read(pay(), "$.status")).isEqualTo("PAID");
		assertItem("PAID", true);
		assertThat(orderStatuses()).containsExactly("PAID");
	}

	@Test
	void expiredOrderIsReplacedOnNextPayment() {
		pay();
		String first = code();
		expire();

		assertThat(pay()).hasStatusOk();
		assertThat(code()).isNotEqualTo(first);
		assertThat(orderStatuses()).containsExactly("EXPIRED", "PENDING");
	}

	/** UC30-BR5: khoản bị trả hai lần thì ghi nhận cả hai đơn, kể cả khi Negotiate đã Complete. */
	@Test
	void lateCallbackIsRecordedAsDuplicate() {
		pay();
		String first = code();
		expire();
		pay();
		assertCallback(FakePaymentGateway.callback(code(), 2_000_000, negotiate * 2), 1);
		setStatus("COMPLETE");
		assertCallback(FakePaymentGateway.callback(first, 2_000_000, negotiate * 2 + 1), 1);

		assertThat(orderStatuses()).containsExactly("PAID", "PAID");
		assertThat(events.stream(ChecklistCompletedEvent.class)).hasSize(1);
		assertThat(titles(sponsorToken)).containsExactlyInAnyOrder(
				"Một khoản hiện kim của Negotiate Mùa hè xanh đã được thanh toán",
				"Một khoản hiện kim của Negotiate Mùa hè xanh đã bị thanh toán hai lần");
	}

	/** Nhấn hai lần cùng lúc chỉ tạo một đơn; callback lặp cùng lúc chỉ ghi nhận một lần. */
	@RepeatedTest(3)
	void concurrentRequestsHaveOneEffect() throws Exception {
		List<MvcTestResult> clicks = runTogether(List.of(this::pay, this::pay));
		assertThat(clicks).anySatisfy(result -> assertThat(result).hasStatusOk());
		assertThat(clicks).allSatisfy(result -> assertThat(result.getResponse().getStatus()).isIn(200, 409));
		assertThat(orderStatuses()).containsExactly("PENDING");

		String callback = FakePaymentGateway.callback(code(), 2_000_000, negotiate);
		runTogether(List.of(() -> api.post("/payments/zalopay/callback", callback),
				() -> api.post("/payments/zalopay/callback", callback)));
		assertItem("PAID", true);
		assertThat(jdbc.sql("select count(*) from payment_callbacks c join payment_orders o on o.id = c.payment_order_id "
				+ "where o.negotiate_id = ?").param(negotiate).query(Long.class).single()).isEqualTo(2);
		assertThat(titles(sponsorToken)).hasSize(1);
	}

	// --- Hỗ trợ ---

	private long insertItem(String type) {
		return jdbc.sql("""
				insert into checklist_items (negotiate_id, type, description, amount, quantity)
				values (:id, cast(:type as checklist_item_type), 'Mục', case when :type = 'CASH' then 2000000 end,
				        case when :type = 'IN_KIND' then 1 end) returning id
				""").param("id", negotiate).param("type", type).query(Long.class).single();
	}

	private MvcTestResult pay() {
		return pay(item);
	}

	private MvcTestResult pay(long itemId) {
		return api.callFromBrowser(HttpMethod.POST,
				"/negotiates/" + negotiate + "/checklist-items/" + itemId + "/payments", sponsorToken);
	}

	private MvcTestResult view() {
		return api.call(HttpMethod.GET, "/negotiates/" + negotiate, volunteerToken, null);
	}

	private void assertItem(String paymentStatus, boolean received) {
		assertThat(ApiClient.<List<Map<String, Object>>>read(view(), "$.checklist[?(@.id == " + item + ")]"))
				.singleElement().satisfies(found -> assertThat(found).containsEntry("paymentStatus", paymentStatus)
						.containsEntry("received", received));
	}

	private void assertCallback(String body, int returnCode) {
		MvcTestResult result = api.post("/payments/zalopay/callback", body);
		assertThat(result).hasStatusOk();
		assertThat(ApiClient.<Integer>read(result, "$.return_code")).isEqualTo(returnCode);
	}

	/** Mã của đơn mới nhất. */
	private String code() {
		return jdbc.sql("select app_trans_id from payment_orders where negotiate_id = ? order by id desc limit 1")
				.param(negotiate).query(String.class).single();
	}

	private List<String> orderStatuses() {
		return jdbc.sql("select status from payment_orders where negotiate_id = ? order by id").param(negotiate)
				.query(String.class).list();
	}

	/** Chữ ký đúng hay sai của các callback khớp đơn của Negotiate này. */
	private List<Boolean> callbacks() {
		return jdbc.sql("""
				select c.mac_valid from payment_callbacks c join payment_orders o on o.id = c.payment_order_id
				where o.negotiate_id = ? order by c.id
				""").param(negotiate).query(Boolean.class).list();
	}

	private void expire() {
		jdbc.sql("""
				update payment_orders set expires_at = now() - interval '1 minute'
				where negotiate_id = ? and status = 'PENDING'
				""").param(negotiate).update();
	}

	private void setStatus(String status) {
		jdbc.sql("update negotiates set status = cast(? as negotiate_status) where id = ?").params(status, negotiate)
				.update();
	}

	private List<String> titles(String token) {
		await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
				select count(*) from event_publication
				where completion_date is null and event_type like 'vosor.server.negotiate.%'
				""").query(Long.class).single() == 0);
		return read(api.call(HttpMethod.GET, "/me/notifications", token, null),
				"$.content[?(@.type == 'NEGOTIATE_UPDATE')].title");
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

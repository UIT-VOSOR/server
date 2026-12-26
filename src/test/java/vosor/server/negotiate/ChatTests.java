package vosor.server.negotiate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
import vosor.server.marketplace.MarketplaceFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;
import static vosor.server.marketplace.MarketplaceFixtures.id;
import static vosor.server.marketplace.MarketplaceFixtures.ids;
import static vosor.server.marketplace.MarketplaceFixtures.postJson;

/** Chat Standard và chat trong Negotiate (UC23, BR24, #56). Phần đẩy qua STOMP kiểm tra ở {@code RealtimeTests}. */
@AccountApiTest
class ChatTests {

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	ApiClient api;

	AccountFixtures accounts;

	MarketplaceFixtures market;

	Login volunteer;

	String volunteerToken;

	Login sponsor;

	String sponsorToken;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		market = new MarketplaceFixtures(jdbc, api);
		volunteer = accounts.account("VOLUNTEER");
		volunteerToken = api.token(volunteer);
		sponsor = accounts.account("SPONSOR");
		sponsorToken = api.token(sponsor);
		jdbc.sql("update volunteer_portfolios set org_name = 'CLB Áo Xanh' where account_id = ?")
				.param(volunteer.id()).update();
	}

	// --- Mở kênh Standard ---

	@Test
	void pairSharesOneStandardChannel() {
		MvcTestResult opened = open(volunteerToken, sponsor);

		assertThat(opened).hasStatusOk();
		assertThat(ApiClient.<Object>read(opened, "$.negotiates")).isEqualTo(List.of());
		assertThat(id(opened, "$.partner.accountId")).isEqualTo(sponsor.id());
		long conversation = id(opened, "$.standard.conversationId");
		assertThat(id(open(volunteerToken, sponsor), "$.standard.conversationId")).isEqualTo(conversation);
		assertThat(id(open(sponsorToken, volunteer), "$.standard.conversationId")).isEqualTo(conversation);
	}

	@Test
	void openingAtTheSameTimeCreatesOneChannel() throws Exception {
		List<Callable<Long>> tasks = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			tasks.add(() -> id(open(volunteerToken, sponsor), "$.standard.conversationId"));
			tasks.add(() -> id(open(sponsorToken, volunteer), "$.standard.conversationId"));
		}

		assertThat(runTogether(tasks)).hasSize(8).containsOnly(standard());
	}

	@Test
	void organizationsOfSameTypeCanChat() {
		assertThat(open(volunteerToken, accounts.account("VOLUNTEER"))).hasStatusOk();
	}

	@Test
	void cannotOpenWithSelfOrUnknownOrganization() {
		assertProblem(open(volunteerToken, volunteer), HttpStatus.BAD_REQUEST, "CANNOT_CHAT_SELF");
		assertProblem(open(volunteerToken, accounts.unverifiedAccount("SPONSOR")), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(open(volunteerToken, new Login(987_654_321, "")), HttpStatus.NOT_FOUND, "NOT_FOUND");
	}

	// --- Gửi và đọc tin ---

	@Test
	void historyIsPagedNewestFirst() {
		long conversation = standard();
		List<Long> sent = IntStream.range(0, 5)
				.mapToObj(i -> id(send(i % 2 == 0 ? volunteerToken : sponsorToken, conversation, "Tin " + i), "$.id"))
				.toList();

		String path = "/conversations/" + conversation + "/messages?size=2";
		List<Long> read = new ArrayList<>();
		String cursor = null;
		do {
			MvcTestResult page = get(sponsorToken, path + (cursor != null ? "&cursor=" + cursor : ""));
			read.addAll(ids(page, "$.content[*].id"));
			cursor = read(page, "$.nextCursor");
		}
		while (cursor != null);

		assertThat(read).isEqualTo(sent.reversed());
	}

	@Test
	void messageIsStrippedAndReturned() {
		long conversation = standard();

		MvcTestResult sent = send(volunteerToken, conversation, "  Xin chào  ");

		assertThat(sent).hasStatus(HttpStatus.CREATED);
		assertThat(ApiClient.<Map<String, Object>>read(sent, "$")).containsEntry("content", "Xin chào")
				.containsEntry("senderAccountId", (int) volunteer.id())
				.containsEntry("conversationId", (int) conversation).containsKeys("id", "sentAt");
		assertThat(ApiClient.<Object>read(messages(sponsorToken, conversation), "$.content[0]"))
				.isEqualTo(read(sent, "$"));
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 2001 })
	void emptyOrTooLongMessageIsRejected(int length) {
		long conversation = standard();

		assertProblem(send(volunteerToken, conversation, "a".repeat(length)), HttpStatus.BAD_REQUEST,
				"VALIDATION_FAILED");
		assertProblem(send(volunteerToken, conversation, "   "), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		assertThat(send(volunteerToken, conversation, "a".repeat(2000))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void onlyParticipantsCanUseConversation() {
		long conversation = standard();
		String outsider = api.token(accounts.account("SPONSOR"));

		assertProblem(messages(outsider, conversation), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(send(outsider, conversation, "Xin chào"), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(markRead(outsider, conversation), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(messages(null, conversation), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
		assertThat(messages(api.adminToken(accounts.admin()), conversation)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void blockedOrganizationNeitherSendsNorReceives() {
		long conversation = standard();
		send(sponsorToken, conversation, "Trước khi bị chặn");
		accounts.setStatus(sponsor.id(), "BLOCKED");

		assertProblem(send(volunteerToken, conversation, "Xin chào"), HttpStatus.CONFLICT, "PARTNER_BLOCKED");
		assertThat(ids(messages(volunteerToken, conversation), "$.content[*].id")).hasSize(1);
		assertThat(ApiClient.<String>read(partners(volunteerToken), "$.content[0].partner.status"))
				.isEqualTo("BLOCKED");
		assertProblem(send(sponsorToken, conversation, "Xin chào"), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
	}

	// --- Danh sách theo đối tác ---

	@Test
	void partnerGroupsStandardChannelAndNegotiates() {
		long first = negotiate("Mùa hè xanh");
		long second = negotiate("Xuân tình nguyện");
		send(sponsorToken, conversationOf(first), "Về hợp đồng");
		send(sponsorToken, standard(), "Chào bạn");
		send(sponsorToken, standard(), "Bạn khỏe không");

		MvcTestResult partners = partners(volunteerToken);

		assertThat(ids(partners, "$.content[*].partner.accountId")).containsExactly(sponsor.id());
		assertThat(ApiClient.<Integer>read(partners, "$.content[0].standard.unreadCount")).isEqualTo(2);
		assertThat(ids(partners, "$.content[0].negotiates[*].negotiateId")).containsExactly(second, first);
		assertThat(ApiClient.<Map<String, Object>>read(partners, "$.content[0].negotiates[1]"))
				.containsEntry("conversationId", (int) conversationOf(first))
				.containsEntry("proposalName", "Mùa hè xanh").containsEntry("status", "PENDING")
				.containsEntry("unreadCount", 1);

		markRead(volunteerToken, standard());
		assertThat(ApiClient.<Integer>read(partners(volunteerToken), "$.content[0].standard.unreadCount")).isZero();
		// Tin của chính mình không tính là chưa đọc
		assertThat(ApiClient.<Integer>read(partners(sponsorToken), "$.content[0].standard.unreadCount")).isZero();
	}

	@Test
	void partnersAreOrderedByLastMessageAndPaged() {
		List<Login> others = List.of(accounts.account("SPONSOR"), accounts.account("SPONSOR"),
				accounts.account("VOLUNTEER"));
		List<Long> conversations = others.stream()
				.map(other -> id(open(volunteerToken, other), "$.standard.conversationId")).toList();
		// Mới mở, chưa có tin nhắn nào thì chưa vào danh sách của bên nào
		assertThat(ids(partners(volunteerToken), "$.content[*].partner.accountId")).isEmpty();
		for (int i : new int[] { 0, 1, 2, 0 }) {
			send(volunteerToken, conversations.get(i), "Xin chào");
		}

		MvcTestResult first = get(volunteerToken, "/me/conversations?size=2");
		assertThat(ids(first, "$.content[*].partner.accountId")).containsExactly(others.get(0).id(),
				others.get(2).id());
		MvcTestResult second = get(volunteerToken,
				"/me/conversations?size=2&cursor=" + ApiClient.<String>read(first, "$.nextCursor"));
		assertThat(ids(second, "$.content[*].partner.accountId")).containsExactly(others.get(1).id());
		assertThat(ApiClient.<Object>read(second, "$.nextCursor")).isNull();
	}

	// --- Chat trong Negotiate ---

	@ParameterizedTest
	@CsvSource({ "PENDING, true", "SIGNED, true", "CANCEL, false", "COMPLETE, false" })
	void closedNegotiateIsReadOnly(String status, boolean writable) {
		long negotiate = negotiate("Mùa hè xanh");
		long conversation = conversationOf(negotiate);
		send(volunteerToken, conversation, "Tin đầu");
		jdbc.sql("update negotiates set status = cast(? as negotiate_status) where id = ?").params(status, negotiate)
				.update();

		MvcTestResult sent = send(sponsorToken, conversation, "Tin sau");

		if (writable) {
			assertThat(sent).hasStatus(HttpStatus.CREATED);
		}
		else {
			assertProblem(sent, HttpStatus.CONFLICT, "NEGOTIATE_CLOSED");
			assertThat(ids(messages(sponsorToken, conversation), "$.content[*].id")).hasSize(1);
			assertThat(send(sponsorToken, standard(), "Qua kênh Standard")).hasStatus(HttpStatus.CREATED);
		}
	}

	// --- Thông báo ---

	@Test
	void oneNotificationPerUnreadRun() {
		long conversation = standard();
		send(volunteerToken, conversation, "Một");
		send(volunteerToken, conversation, "Hai");
		assertThat(awaitNotifications(sponsorToken, 1).getFirst()).containsEntry("type", "NEW_MESSAGE")
				.containsEntry("title", "Tin nhắn mới từ CLB Áo Xanh").containsEntry("content", null)
				.containsEntry("refType", "CONVERSATION").containsEntry("refId", (int) conversation);

		markRead(sponsorToken, conversation);
		send(volunteerToken, conversation, "Ba");
		send(volunteerToken, conversation, "Bốn");

		awaitNotifications(sponsorToken, 2);
		awaitEventsHandled();
		assertThat(newMessages(sponsorToken)).hasSize(2);
		assertThat(newMessages(volunteerToken)).isEmpty();
	}

	@Test
	void negotiateMessageLeadsToNegotiate() {
		long negotiate = negotiate("Mùa hè xanh");
		send(volunteerToken, conversationOf(negotiate), "Xin chào");

		assertThat(awaitNotifications(sponsorToken, 1).getFirst()).containsEntry("refType", "NEGOTIATE")
				.containsEntry("refId", (int) negotiate);
	}

	/** Gửi cùng lúc: chỉ một tin mở đầu lượt chưa đọc, và {@code sent_at} không trùng nhau. */
	@Test
	void concurrentMessagesKeepOrderAndNotifyOnce() throws Exception {
		long conversation = standard();
		List<Callable<Long>> tasks = IntStream.range(0, 8)
				.<Callable<Long>>mapToObj(i -> () -> id(send(volunteerToken, conversation, "Tin " + i), "$.id"))
				.toList();

		assertThat(runTogether(tasks)).doesNotHaveDuplicates().hasSize(8);

		assertThat(jdbc.sql("select count(distinct sent_at) from messages where conversation_id = ?")
				.param(conversation).query(Long.class).single()).isEqualTo(8);
		awaitNotifications(sponsorToken, 1);
		awaitEventsHandled();
		assertThat(newMessages(sponsorToken)).hasSize(1);
	}

	// --- Hỗ trợ ---

	private long standard() {
		return id(open(volunteerToken, sponsor), "$.standard.conversationId");
	}

	private MvcTestResult open(String token, Login partner) {
		return api.call(HttpMethod.POST, "/organizations/" + partner.id() + "/conversation", token, null);
	}

	private MvcTestResult send(String token, long conversation, String content) {
		return api.call(HttpMethod.POST, "/conversations/" + conversation + "/messages", token,
				"{\"content\": \"%s\"}".formatted(content));
	}

	private MvcTestResult markRead(String token, long conversation) {
		return api.call(HttpMethod.POST, "/conversations/" + conversation + "/read", token, null);
	}

	private MvcTestResult messages(String token, long conversation) {
		return get(token, "/conversations/" + conversation + "/messages");
	}

	private MvcTestResult partners(String token) {
		return get(token, "/me/conversations");
	}

	private MvcTestResult get(String token, String path) {
		return api.call(HttpMethod.GET, path, token, null);
	}

	/** Ghép đôi thật qua Apply và Interest. */
	private long negotiate(String proposalName) {
		long proposal = market.proposal(volunteer, proposalName);
		long cash = market.cashPackage(sponsor, "Gói vàng", 1_000_000);
		String post = "/posts/" + market.post(sponsorToken, postJson("S", "PUBLIC", null, cash));
		long apply = id(market.apply(volunteerToken, post, proposal), "$.requestId");
		return id(market.interest(sponsorToken, "/requests/" + apply, cash), "$.negotiateId");
	}

	private long conversationOf(long negotiate) {
		return jdbc.sql("select conversation_id from negotiates where id = ?").param(negotiate).query(Long.class)
				.single();
	}

	private List<Map<String, Object>> newMessages(String token) {
		return read(get(token, "/me/notifications"), "$.content[?(@.type == 'NEW_MESSAGE')]");
	}

	private List<Map<String, Object>> awaitNotifications(String token, int count) {
		await().atMost(Duration.ofSeconds(10))
				.untilAsserted(() -> assertThat(newMessages(token)).hasSizeGreaterThanOrEqualTo(count));
		return newMessages(token);
	}

	/** Chờ các sự kiện chat đã phát được xử lý xong, để khẳng định không có thông báo thừa. */
	private void awaitEventsHandled() {
		await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
				select count(*) from event_publication
				where completion_date is null and event_type like 'vosor.server.negotiate.%'
				""").query(Long.class).single() == 0);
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

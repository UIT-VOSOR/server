package vosor.server.common.realtime;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.TestcontainersConfiguration;
import vosor.server.account.AccountFixtures;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.AccountSanctions;
import vosor.server.account.ApiClient;
import vosor.server.account.WarningCause;
import vosor.server.account.WarningNotice;
import vosor.server.account.WarningReason;
import vosor.server.common.RealtimePublisher;
import vosor.server.common.mail.FakeMailConfiguration;
import vosor.server.common.mail.InMemoryMailTransport;
import vosor.server.common.storage.FakeStorageConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/** Kết nối STOMP qua WebSocket thật (#55). Giới hạn đặt thấp để kiểm tra được. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
		"vosor.client-ip.behind-cloudflare=true",
		"vosor.client-ip.cloudflare-secret=" + StompClient.CLOUDFLARE_SECRET, "vosor.realtime.max-sessions=6",
		"vosor.realtime.max-sessions-per-account=2", "vosor.realtime.max-guest-sessions=3",
		"vosor.realtime.max-guest-sessions-per-ip=2" })
@Import({ TestcontainersConfiguration.class, FakeMailConfiguration.class, FakeStorageConfiguration.class })
class RealtimeTests {

	private static final String IP = "203.0.113.1";

	private final List<StompClient> clients = new ArrayList<>();

	@LocalServerPort
	int port;

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	SimpMessagingTemplate broker;

	@Autowired
	RealtimePublisher publisher;

	@Autowired
	ConnectionRegistry connections;

	@Autowired
	AccountSanctions sanctions;

	@Autowired
	InMemoryMailTransport mails;

	private AccountFixtures accounts;

	private ApiClient api;

	@BeforeEach
	void setUp() {
		accounts = new AccountFixtures(jdbc);
		HttpHeaders fromCloudflare = new HttpHeaders();
		fromCloudflare.set("X-Vosor-Edge-Secret", StompClient.CLOUDFLARE_SECRET);
		api = new ApiClient(context, fromCloudflare);
	}

	@AfterEach
	void closeAll() throws InterruptedException {
		clients.forEach(StompClient::close);
		awaitConnections(0);
	}

	// --- CONNECT ---

	@Test
	void ticketConnectsOnce() {
		String ticket = ticket(api.token(accounts.account("SPONSOR")));

		assertThat(open().connect("ticket:" + ticket)).startsWith("CONNECTED");

		StompClient reuse = open();
		assertError(reuse.connect("ticket:" + ticket), "UNAUTHORIZED");
		reuse.closeCode();
	}

	@Test
	void tokenConnects() {
		assertThat(open().connect(bearer(api.token(accounts.account("VOLUNTEER"))))).startsWith("CONNECTED");
	}

	@ParameterizedTest
	@ValueSource(strings = { "ticket:sai", "ticket:", "Authorization:Bearer sai", "Authorization:Basic abc" })
	void wrongCredentialsAreNotDowngradedToGuest(String header) {
		StompClient client = open();

		assertError(client.connect(header), "UNAUTHORIZED");
		client.closeCode();
	}

	@Test
	void ticketOfClosedLoginSessionIsRejected() {
		String token = api.token(accounts.account("SPONSOR"));
		String ticket = ticket(token);
		api.call(HttpMethod.POST, "/auth/logout", token, null);

		assertError(open().connect("ticket:" + ticket), "UNAUTHORIZED");
	}

	@Test
	void ticketApiRequiresActiveAccount() {
		Login account = accounts.account("SPONSOR");
		String token = api.token(account);
		accounts.setStatus(account.id(), "BLOCKED");

		ApiClient.assertProblem(api.call(HttpMethod.POST, "/realtime/tickets", null, null), HttpStatus.UNAUTHORIZED,
				"UNAUTHORIZED");
		ApiClient.assertProblem(api.call(HttpMethod.POST, "/realtime/tickets", token, null), HttpStatus.FORBIDDEN,
				"ACCOUNT_BLOCKED");
		assertError(open().connect(bearer(token)), "ACCOUNT_BLOCKED");
	}

	@Test
	void secondConnectIsRejected() {
		StompClient client = open();
		client.connect("");

		assertError(client.connect(bearer(api.token(accounts.account("SPONSOR")))), "BAD_REQUEST");
	}

	@Test
	void foreignOriginIsRejected() {
		assertThatThrownBy(() -> new StompClient(port, IP, "https://evil.example"))
				.isInstanceOf(CompletionException.class);
		clients.add(new StompClient(port, IP, "http://localhost:3000"));
	}

	// --- SUBSCRIBE, SEND ---

	@Test
	void onlyParticipantsReceiveConversation() throws InterruptedException {
		Login member = accounts.account("SPONSOR");
		String topic = "/topic/conversations/" + conversation(member.id(), accounts.account("VOLUNTEER").id());

		assertReceives(connected(bearer(api.token(member))), topic);
		assertDenied(connected(bearer(api.token(accounts.account("SPONSOR")))), topic);
		assertDenied(connected(""), topic);
	}

	@Test
	void adminWithSameIdIsNotParticipant() {
		Login admin = accounts.admin();
		// Tài khoản có id trùng id của Quản trị viên
		jdbc.sql("""
				insert into accounts (id, email, password_hash, account_type) overriding system value
				values (?, ?, 'x', 'SPONSOR') on conflict (id) do nothing
				""").params(admin.id(), AccountFixtures.newEmail()).update();
		long conversation = conversation(admin.id(), accounts.account("VOLUNTEER").id());

		assertDenied(connected(bearer(api.adminToken(admin))), "/topic/conversations/" + conversation);
	}

	@Test
	void guestSeesOnlyLivePublicPresent() throws InterruptedException {
		Login owner = accounts.account("SPONSOR");

		assertReceives(connected(""), present(owner, "PUBLIC", "LIVE"));
		assertDenied(connected(""), present(owner, "VERIFIED_ONLY", "LIVE"));
		assertDenied(connected(""), present(owner, "PUBLIC", "PENDING"));
	}

	@Test
	void presentOfBlockedOwnerIsHidden() {
		Login owner = accounts.account("SPONSOR");
		String topic = present(owner, "PUBLIC", "LIVE");
		accounts.setStatus(owner.id(), "BLOCKED");

		assertDenied(connected(""), topic);
	}

	@Test
	void visibilityIsReadAgainAtEachSubscribe() throws InterruptedException {
		Login viewer = accounts.account("SPONSOR");
		String topic = present(accounts.account("SPONSOR"), "VERIFIED_ONLY", "LIVE");
		StompClient client = connected(bearer(api.token(viewer)));

		accounts.setVerified(viewer.id(), true);
		assertReceives(client, topic);

		accounts.setVerified(viewer.id(), false);
		assertDenied(client, topic);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/topic/**", "/topic/present-sessions/*", "/topic/present-sessions/{id}",
			"/topic/present-sessions/1/x", "/topic/present-sessions/0", "/topic/present-sessions/99999999999999999999",
			"/topic/unknown/1", "/user/queue/x", "/user/queue/notifications",
			"/user/account:1/queue/notifications", "/queue/notifications", "" })
	void nonExactDestinationIsRejected(String destination) {
		assertDenied(connected(""), destination);
	}

	@ParameterizedTest
	@ValueSource(strings = { "SEND\ndestination:/topic/present-sessions/1\n\nx", "BEGIN\ntransaction:t\n\n" })
	void clientCannotSend(String frame) {
		StompClient client = connected("");

		assertError(client.exchange(frame), "FRAME_NOT_ALLOWED");
		client.closeCode();
	}

	@Test
	void subscribeBeforeConnectIsRejected() {
		StompClient client = open();
		client.subscribe("/topic/present-sessions/1");

		assertError(client.next(), "BAD_REQUEST");
	}

	// --- Thông báo (#54) ---

	@Test
	void newNotificationReachesOnlyItsAccount() throws InterruptedException {
		Login account = accounts.account("SPONSOR");
		String token = api.token(account);
		StompClient phone = notified(account, bearer(token));
		StompClient web = notified(account, "ticket:" + ticket(token));
		StompClient other = notified(accounts.account("SPONSOR"));

		sanctions.warn(account.id(), accounts.admin().id(), new WarningNotice("Nội dung sai sự thật", 7),
				new WarningCause(WarningReason.MANUAL, null));

		String frame = phone.next();
		assertThat(frame).startsWith("MESSAGE").contains("destination:/user/queue/notifications\n");
		String pushed = frame.substring(frame.indexOf("\n\n") + 2, frame.length() - 1);
		assertThat(web.next()).endsWith(pushed + "\0");
		assertThat(other.poll(Duration.ofMillis(500))).isNull();

		// Client bị lỡ thì lấy lại được đúng nội dung này qua REST
		Map<String, Object> stored = ApiClient.read(api.call(HttpMethod.GET, "/me/notifications", token, null),
				"$.content[0]");
		assertThat(JsonPath.<Map<String, Object>>read(pushed, "$")).isEqualTo(stored)
				.containsEntry("content", "Nội dung sai sự thật");
	}

	/** Id của Quản trị viên và tổ chức có thể trùng nhau. */
	@Test
	void adminDoesNotReceiveNotificationsOfAccountWithSameId() throws InterruptedException {
		Login admin = accounts.admin();
		StompClient client = connected(bearer(api.adminToken(admin)));
		client.subscribe("/user/queue/notifications");
		Thread.sleep(300);

		publisher.sendNotification(admin.id(), Map.of("id", 1));

		assertThat(client.poll(Duration.ofMillis(500))).isNull();
		assertThat(client.isOpen()).isTrue();
	}

	private StompClient notified(Login account) throws InterruptedException {
		return notified(account, bearer(api.token(account)));
	}

	/** Kết nối và chờ tới khi broker đã ghi nhận SUBSCRIBE. */
	private StompClient notified(Login account, String header) throws InterruptedException {
		StompClient client = connected(header);
		client.subscribe("/user/queue/notifications");
		String frame = null;
		for (int i = 0; i < 50 && frame == null; i++) {
			publisher.sendNotification(account.id(), Map.of("probe", i));
			frame = client.poll(Duration.ofMillis(200));
		}
		assertThat(frame).startsWith("MESSAGE");
		for (StompClient each : clients) {
			while (each.poll(Duration.ofMillis(200)) != null) {
			}
		}
		return client;
	}

	// --- Chat (#56) ---

	@Test
	void sentMessageReachesBothMembers() throws InterruptedException {
		Login sender = accounts.account("SPONSOR");
		Login recipient = accounts.account("VOLUNTEER");
		long conversation = conversation(sender.id(), recipient.id());
		String topic = "/topic/conversations/" + conversation;
		String token = api.token(sender);
		StompClient senderClient = connected(bearer(token));
		StompClient recipientClient = connected(bearer(api.token(recipient)));
		assertReceives(senderClient, topic);
		assertReceives(recipientClient, topic);
		drain(senderClient);
		drain(recipientClient);

		Map<String, Object> sent = ApiClient.read(api.call(HttpMethod.POST,
				"/conversations/" + conversation + "/messages", token, "{\"content\": \"Xin chào\"}"), "$");

		for (StompClient client : List.of(senderClient, recipientClient)) {
			String frame = client.next();
			assertThat(frame).startsWith("MESSAGE").contains("destination:" + topic + "\n");
			String body = frame.substring(frame.indexOf("\n\n") + 2, frame.length() - 1);
			assertThat(JsonPath.<Map<String, Object>>read(body, "$")).isEqualTo(sent)
					.containsEntry("content", "Xin chào");
		}
	}

	private static void drain(StompClient client) throws InterruptedException {
		while (client.poll(Duration.ofMillis(200)) != null) {
		}
	}

	// --- Đóng kết nối, giới hạn ---

	@Test
	void blockingAccountClosesItsConnections() {
		Login account = accounts.account("SPONSOR");
		String token = api.token(account);
		StompClient first = connected(bearer(token));
		StompClient second = connected(bearer(token));
		StompClient other = connected(bearer(api.token(accounts.account("SPONSOR"))));

		sanctions.block(account.id(), accounts.admin().id(), "Vi phạm", null);

		assertThat(first.closeCode()).isEqualTo(4003);
		assertThat(second.closeCode()).isEqualTo(4003);
		assertThat(other.isOpen()).isTrue();
	}

	@Test
	void logoutClosesOnlyConnectionsOfThatLogin() {
		Login account = accounts.account("SPONSOR");
		String loggedOut = api.token(account);
		StompClient first = connected(bearer(loggedOut));
		StompClient otherDevice = connected(bearer(api.token(account)));

		api.call(HttpMethod.POST, "/auth/logout", loggedOut, null);

		assertThat(first.closeCode()).isEqualTo(4002);
		assertThat(otherDevice.isOpen()).isTrue();
	}

	@Test
	void adminLogoutClosesConnection() {
		String token = api.adminToken(accounts.admin());
		StompClient client = connected(bearer(token));

		api.call(HttpMethod.POST, "/admin/auth/logout", token, null);

		assertThat(client.closeCode()).isEqualTo(4002);
	}

	@Test
	void passwordResetClosesAllConnectionsOfAccount() {
		Login account = accounts.account("SPONSOR");
		StompClient first = connected(bearer(api.token(account)));
		StompClient second = connected(bearer(api.token(account)));
		StompClient other = connected(bearer(api.token(accounts.account("SPONSOR"))));
		StompClient guest = connected("");

		api.post("/auth/forgot-password", "{\"email\": \"%s\"}".formatted(account.email()));
		await().atMost(Duration.ofSeconds(10)).until(() -> !mails.sentTo(account.email()).isEmpty());
		Matcher link = Pattern.compile("token=([\\w-]+)").matcher(mails.sentTo(account.email()).getFirst().text());
		assertThat(link.find()).isTrue();
		assertThat(api.post("/auth/reset-password",
				"{\"token\": \"%s\", \"newPassword\": \"matkhaumoi456\"}".formatted(link.group(1))))
				.hasStatus(HttpStatus.NO_CONTENT);

		assertThat(first.closeCode()).isEqualTo(4002);
		assertThat(second.closeCode()).isEqualTo(4002);
		assertThat(other.isOpen()).isTrue();
		assertThat(guest.isOpen()).isTrue();
	}

	@Test
	void newestConnectionReplacesOldestOfAccount() {
		String token = api.token(accounts.account("SPONSOR"));
		StompClient first = connected(bearer(token));
		StompClient second = connected(bearer(token));
		StompClient third = connected(bearer(token));

		assertThat(first.closeCode()).isEqualTo(4001);
		assertThat(second.isOpen()).isTrue();
		assertThat(third.isOpen()).isTrue();
	}

	@Test
	void guestsAreLimitedPerIpAndInTotal() {
		connected("");
		connected("");
		assertError(open().connect(""), "TOO_MANY_GUEST_SESSIONS");

		connect("203.0.113.2", "");
		assertError(open("203.0.113.3").connect(""), "TOO_MANY_GUEST_SESSIONS");

		// Người đã đăng nhập không dùng chỗ của Khách
		connected(bearer(api.token(accounts.account("SPONSOR"))));
	}

	@Test
	void fullServerRejectsNewConnections() throws InterruptedException {
		for (int i = 0; i < 3; i++) {
			String token = api.token(accounts.account("SPONSOR"));
			connected(bearer(token));
			connected(bearer(token));
		}

		assertThat(open().closeCode()).isEqualTo(1013);

		clients.getFirst().close();
		awaitConnections(5);
		connected("");
	}

	@Test
	void idleSocketsAreLimitedPerIp() {
		open();
		open();

		assertThat(open().closeCode()).isEqualTo(1013);
		connect("203.0.113.2", "");
	}

	// --- Hạ tầng dùng chung ---

	/** Spring STOMP khai báo executor và scheduler riêng; chúng không được thay thế bean mặc định của Boot. */
	@Test
	void scheduledJobsAndAsyncListenersKeepTheirPools() {
		assertThat(context.getBean("taskScheduler", ThreadPoolTaskScheduler.class).getThreadNamePrefix())
				.isEqualTo("vosor-scheduler-");
		assertThat(context.getBean(AsyncConfigurer.class).getAsyncExecutor())
				.isSameAs(context.getBean("applicationTaskExecutor"));
	}

	private void assertReceives(StompClient client, String topic) throws InterruptedException {
		client.subscribe(topic);
		// Broker ghi nhận SUBSCRIBE bất đồng bộ nên gửi lại tới khi client nhận được
		String frame = null;
		for (int i = 0; i < 50 && frame == null; i++) {
			broker.convertAndSend(topic, (Object) Map.of("text", "Xin chào"));
			frame = client.poll(Duration.ofMillis(200));
		}
		assertThat(frame).startsWith("MESSAGE").contains("destination:" + topic).contains("{\"text\":\"Xin chào\"}");
		// Bỏ các bản gửi lại còn trên đường
		while (client.poll(Duration.ofMillis(300)) != null) {
		}
	}

	private static void assertDenied(StompClient client, String destination) {
		client.subscribe(destination);
		assertError(client.next(), "SUBSCRIBE_DENIED");
		client.closeCode();
	}

	private static void assertError(String frame, String code) {
		assertThat(frame).startsWith("ERROR").contains("message:" + code + "\n");
	}

	private String ticket(String token) {
		return ApiClient.read(api.call(HttpMethod.POST, "/realtime/tickets", token, null), "$.ticket");
	}

	private static String bearer(String token) {
		return "Authorization:Bearer " + token;
	}

	private StompClient open() {
		return open(IP);
	}

	private StompClient open(String ip) {
		StompClient client = new StompClient(port, ip, null);
		clients.add(client);
		return client;
	}

	private StompClient connected(String header) {
		return connect(IP, header);
	}

	private StompClient connect(String ip, String header) {
		StompClient client = open(ip);
		assertThat(client.connect(header)).startsWith("CONNECTED");
		return client;
	}

	private void awaitConnections(int expected) throws InterruptedException {
		for (int i = 0; i < 100 && connections.size() != expected; i++) {
			Thread.sleep(50);
		}
		assertThat(connections.size()).isEqualTo(expected);
	}

	private long conversation(long firstAccountId, long secondAccountId) {
		long id = jdbc.sql("insert into conversations (type) values ('STANDARD') returning id").query(Long.class)
				.single();
		jdbc.sql("insert into conversation_participants (conversation_id, account_id) values (?, ?), (?, ?)")
				.params(id, firstAccountId, id, secondAccountId).update();
		return id;
	}

	private String present(Login owner, String visibility, String status) {
		return "/topic/present-sessions/" + jdbc.sql("""
				insert into present_sessions (owner_account_id, caption, visibility, status, live_input_id)
				values (?, 'Phiên mẫu', cast(? as visibility), cast(? as present_status), gen_random_uuid()::text)
				returning id
				""").params(owner.id(), visibility, status).query(Long.class).single();
	}

}

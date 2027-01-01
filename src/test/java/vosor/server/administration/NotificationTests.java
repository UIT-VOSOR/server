package vosor.server.administration;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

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
import vosor.server.account.AccountUnblockedEvent;
import vosor.server.account.ApiClient;
import vosor.server.administration.application.EventNotificationService;
import vosor.server.common.mail.InMemoryMailTransport;
import vosor.server.marketplace.MarketplaceFixtures;
import vosor.server.marketplace.RequestsMatchedEvent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.marketplace.MarketplaceFixtures.id;
import static vosor.server.marketplace.MarketplaceFixtures.postJson;

/** Thông báo (UC36) và email ghép đôi, xác minh (BR39), từ thao tác nghiệp vụ tới API và hộp thư. */
@AccountApiTest
class NotificationTests {

	static final String WARNING = "{\"message\": \"Nội dung sai sự thật\", \"durationDays\": 7}";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	InMemoryMailTransport mails;

	@Autowired
	EventNotificationService eventNotifications;

	ApiClient api;

	AccountFixtures accounts;

	MarketplaceFixtures market;

	Login volunteer;

	String volunteerToken;

	Login sponsor;

	String sponsorToken;

	String adminToken;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		market = new MarketplaceFixtures(jdbc, api);
		volunteer = accounts.account("VOLUNTEER");
		volunteerToken = api.token(volunteer);
		sponsor = accounts.account("SPONSOR");
		sponsorToken = api.token(sponsor);
		adminToken = api.adminToken(accounts.admin());
		jdbc.sql("update volunteer_portfolios set org_name = 'CLB Áo Xanh' where account_id = ?")
				.param(volunteer.id()).update();
		jdbc.sql("update sponsor_portfolios set company_name = 'Công ty Mặt Trời' where account_id = ?")
				.param(sponsor.id()).update();
	}

	@Test
	void requestsAndMatchNotifyBothSidesAndSendEmails() {
		long proposal = market.proposal(volunteer, "Mùa hè xanh");
		long cash = market.cashPackage(sponsor, "Gói vàng", 1_000_000);
		String sponsorPost = "/posts/" + market.post(sponsorToken, postJson("S", "PUBLIC", null, cash));
		long applyId = id(market.apply(volunteerToken, sponsorPost, proposal), "$.requestId");

		Map<String, Object> apply = awaitNotifications(sponsorToken, 1).getFirst();
		assertThat(apply).containsEntry("type", "NEW_REQUEST")
				.containsEntry("title", "Bạn có yêu cầu Apply mới từ CLB Áo Xanh")
				.containsEntry("refType", "CONNECTION_REQUEST").containsEntry("refId", (int) applyId)
				.containsEntry("read", false);
		assertThat(mails.sentTo(sponsor.email())).isEmpty();

		MvcTestResult matched = market.interest(sponsorToken, "/requests/" + applyId, cash);
		long negotiateId = id(matched, "$.negotiateId");

		String title = "Ghép đôi thành công: Negotiate cho Mùa hè xanh đã được mở";
		assertThat(awaitNotifications(volunteerToken, 2)).extracting(row -> row.get("title"))
				.containsExactlyInAnyOrder("Bạn có yêu cầu Interest mới từ Công ty Mặt Trời", title);
		assertThat(awaitNotifications(sponsorToken, 2).getFirst()).containsEntry("type", "NEGOTIATE_MATCHED")
				.containsEntry("title", title).containsEntry("refType", "NEGOTIATE")
				.containsEntry("refId", (int) negotiateId);

		assertMatchEmail(volunteer, "Xin chào CLB Áo Xanh, bạn đã ghép đôi thành công với Công ty Mặt Trời");
		assertMatchEmail(sponsor, "Xin chào Công ty Mặt Trời, bạn đã ghép đôi thành công với CLB Áo Xanh");

		// Sự kiện được phát lại: không thêm thông báo cho bên nào
		eventNotifications.requestsMatched(
				new RequestsMatchedEvent(negotiateId, proposal, volunteer.id(), sponsor.id()));
		assertThat(notifications(volunteerToken)).hasSize(2);
		assertThat(notifications(sponsorToken)).hasSize(2);
	}

	/** Tên Proposal dài tối đa 255 ký tự, tiêu đề vẫn phải vừa cột. */
	@Test
	void longNamesAreShortenedInTitle() {
		long proposal = market.proposal(volunteer, "ề".repeat(255));

		eventNotifications.requestsMatched(
				new RequestsMatchedEvent(987_654_321, proposal, volunteer.id(), sponsor.id()));

		assertThat((String) notifications(volunteerToken).getFirst().get("title")).hasSize(255)
				.startsWith("Ghép đôi thành công: Negotiate cho ề").endsWith("ề… đã được mở");
	}

	@Test
	void verificationResultIsNotifiedAndEmailed() {
		long denied = requestVerification();
		review(denied, "deny", "{\"reason\": \"Thiếu giấy tờ\"}");
		assertThat(awaitNotifications(sponsorToken, 1).getFirst()).containsEntry("type", "VERIFICATION_RESULT")
				.containsEntry("title", "Yêu cầu xác minh của bạn đã được từ chối")
				.containsEntry("content", "Thiếu giấy tờ").containsEntry("refType", "VERIFICATION_REQUEST")
				.containsEntry("refId", (int) denied);
		awaitMails(sponsor, 1);
		assertThat(mails.sentTo(sponsor.email()).getFirst()).satisfies(mail -> {
			assertThat(mail.subject()).isEqualTo("[VOSOR] Yêu cầu xác minh của bạn đã bị từ chối");
			assertThat(mail.text()).contains("Xin chào Công ty Mặt Trời", "Lý do: Thiếu giấy tờ.");
		});

		review(requestVerification(), "accept", null);
		assertThat(awaitNotifications(sponsorToken, 2).getFirst())
				.containsEntry("title", "Yêu cầu xác minh của bạn đã được chấp nhận").containsEntry("content", null);
		awaitMails(sponsor, 2);
		assertThat(mails.sentTo(sponsor.email()).getLast().subject())
				.isEqualTo("[VOSOR] Yêu cầu xác minh của bạn đã được chấp nhận");
	}

	@Test
	void warningsCarryMessageAndTarget() {
		admin("/organizations/" + sponsor.id() + "/warnings", WARNING);
		assertThat(awaitNotifications(sponsorToken, 1).getFirst()).containsEntry("type", "WARNING")
				.containsEntry("title", "Tài khoản của bạn đã bị cảnh cáo")
				.containsEntry("content", "Nội dung sai sự thật").containsEntry("refType", "ACCOUNT")
				.containsEntry("refId", (int) sponsor.id());

		accounts.setVerified(sponsor.id(), true);
		admin("/organizations/" + sponsor.id() + "/revoke-verification", WARNING);
		assertThat(awaitNotifications(sponsorToken, 2).getFirst()).containsEntry("type", "VERIFICATION_REVOKED")
				.containsEntry("title", "Tick xanh Verified của bạn đã bị thu hồi và tài khoản bị cảnh cáo");
	}

	@Test
	void reportResultGoesToReporterAndWarningToAuthor() {
		long post = market.post(volunteerToken,
				postJson("P", "PUBLIC", market.proposal(volunteer, "Mùa hè xanh")));
		long resolved = report("POST", post);
		admin("/reports/" + resolved + "/resolve", "{\"actions\": [\"DELETE_POST\", \"WARN\"], \"warning\": "
				+ WARNING + ", \"note\": \"Ghi chú nội bộ\"}");

		assertThat(awaitNotifications(sponsorToken, 1).getFirst()).containsEntry("type", "REPORT_RESULT")
				.containsEntry("title", "Báo cáo của bạn đã được xử lý")
				.containsEntry("content", "Quản trị viên đã áp dụng biện pháp xử lý.")
				.containsEntry("refType", "POST").containsEntry("refId", (int) post);
		assertThat(awaitNotifications(volunteerToken, 1).getFirst()).containsEntry("type", "WARNING")
				.containsEntry("title", "Bài đăng của bạn đã bị xóa do vi phạm và tài khoản bị cảnh cáo")
				.containsEntry("refType", "POST").containsEntry("refId", (int) post);

		admin("/reports/" + report("PORTFOLIO", volunteer.id()) + "/dismiss", "{}");
		assertThat(awaitNotifications(sponsorToken, 2).getFirst())
				.containsEntry("content", "Quản trị viên đã xem xét và bỏ qua báo cáo.")
				.containsEntry("refType", "ACCOUNT").containsEntry("refId", (int) volunteer.id());
	}

	/** Quyết định D-17: bị chặn vẫn đọc được thông báo, các API khác thì không. */
	@Test
	void blockedOrganizationStillReadsItsNotifications() {
		admin("/organizations/" + sponsor.id() + "/block", "{\"reason\": \"Lừa đảo\"}");

		Map<String, Object> block = awaitNotifications(sponsorToken, 1).getFirst();
		assertThat(block).containsEntry("type", "BLOCK").containsEntry("title", "Tài khoản của bạn đã bị chặn")
				.containsEntry("content", "Lừa đảo");
		assertThat(markRead(sponsorToken, block)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(unread(sponsorToken)).isZero();
		assertProblem(api.call(HttpMethod.GET, "/me/requests/sent", sponsorToken, null), HttpStatus.FORBIDDEN,
				"ACCOUNT_BLOCKED");

		admin("/organizations/" + sponsor.id() + "/unblock", null);
		assertThat(awaitNotifications(sponsorToken, 2).getFirst())
				.containsEntry("title", "Tài khoản của bạn đã bị bỏ chặn").containsEntry("content", null);
	}

	@Test
	void readingMarksOnlyOwnNotification() {
		notify(sponsor, 1);
		notify(sponsor, 2);
		Map<String, Object> first = notifications(sponsorToken).getLast();
		assertThat(unread(sponsorToken)).isEqualTo(2);

		assertProblem(markRead(volunteerToken, first), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertThat(unread(sponsorToken)).isEqualTo(2);

		assertThat(markRead(sponsorToken, first)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(markRead(sponsorToken, first)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(unread(sponsorToken)).isEqualTo(1);
		assertThat(notifications(sponsorToken)).extracting(row -> row.get("read")).containsExactly(false, true);
		assertThat(unread(volunteerToken)).isZero();
	}

	@Test
	void listIsPagedByCursorNewestFirst() {
		IntStream.rangeClosed(1, 5).forEach(number -> notify(sponsor, number));
		List<Object> all = notifications(sponsorToken).stream().map(row -> row.get("id")).toList();
		assertThat(all).hasSize(5);

		MvcTestResult first = api.call(HttpMethod.GET, "/me/notifications?size=3", sponsorToken, null);
		MvcTestResult second = api.call(HttpMethod.GET,
				"/me/notifications?size=3&cursor=" + ApiClient.<String>read(first, "$.nextCursor"), sponsorToken, null);

		assertThat(ApiClient.<List<Object>>read(first, "$.content[*].id")).isEqualTo(all.subList(0, 3));
		assertThat(ApiClient.<List<Object>>read(second, "$.content[*].id")).isEqualTo(all.subList(3, 5));
		assertThat(ApiClient.<String>read(second, "$.nextCursor")).isNull();
	}

	@Test
	void onlyOrganizationsHaveNotifications() {
		for (String path : List.of("/me/notifications", "/me/notifications/unread-count")) {
			assertProblem(api.call(HttpMethod.GET, path, null, null), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");
			assertProblem(api.call(HttpMethod.GET, path, adminToken, null), HttpStatus.FORBIDDEN, "FORBIDDEN");
		}
		assertProblem(api.call(HttpMethod.POST, "/me/notifications/1/read", adminToken, null), HttpStatus.FORBIDDEN,
				"FORBIDDEN");
	}

	private void assertMatchEmail(Login recipient, String greeting) {
		awaitMails(recipient, 1);
		assertThat(mails.sentTo(recipient.email())).singleElement().satisfies(mail -> {
			assertThat(mail.subject())
					.isEqualTo("[VOSOR] Ghép đôi thành công: Negotiate cho Mùa hè xanh đã được mở");
			assertThat(mail.text()).contains(greeting + " cho Proposal Mùa hè xanh.");
		});
	}

	private void awaitMails(Login recipient, int count) {
		await().atMost(Duration.ofSeconds(10))
				.untilAsserted(() -> assertThat(mails.sentTo(recipient.email())).hasSize(count));
	}

	private void notify(Login recipient, long blockId) {
		eventNotifications.accountUnblocked(new AccountUnblockedEvent(blockId, recipient.id()));
	}

	private long requestVerification() {
		return id(api.call(HttpMethod.POST, "/me/verification-requests", sponsorToken, "{}"), "$.id");
	}

	private void review(long requestId, String decision, String json) {
		admin("/verification-requests/" + requestId + "/" + decision, json);
	}

	private long report(String targetType, long targetId) {
		return id(api.call(HttpMethod.POST, "/reports", sponsorToken,
				"{\"targetType\": \"%s\", \"targetId\": %d, \"reason\": \"Lừa đảo\"}".formatted(targetType, targetId)),
				"$.id");
	}

	private void admin(String path, String json) {
		assertThat(api.call(HttpMethod.POST, "/admin" + path, adminToken, json)).hasStatus2xxSuccessful();
	}

	private MvcTestResult markRead(String token, Map<String, Object> notification) {
		return api.call(HttpMethod.POST, "/me/notifications/" + notification.get("id") + "/read", token, null);
	}

	private int unread(String token) {
		return ApiClient.read(api.call(HttpMethod.GET, "/me/notifications/unread-count", token, null), "$.count");
	}

	private List<Map<String, Object>> notifications(String token) {
		return ApiClient.read(api.call(HttpMethod.GET, "/me/notifications", token, null), "$.content");
	}

	private List<Map<String, Object>> awaitNotifications(String token, int count) {
		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(token)).hasSize(count));
		return notifications(token);
	}

}

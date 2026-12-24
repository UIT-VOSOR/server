package vosor.server.account;

import java.util.List;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import vosor.server.TestcontainersConfiguration;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.common.ApiPaths;

import static org.assertj.core.api.Assertions.assertThat;

/** Giới hạn tần suất theo IP và log có cấu trúc của đăng nhập, thao tác quản trị, trên chuỗi filter thật. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RequestGuardTests {

	static final String AUTH = ApiPaths.V1 + "/auth";

	static final String ADMIN_AUTH = ApiPaths.ADMIN_V1 + "/auth";

	@Autowired
	MockMvcTester mvc;

	@Autowired
	JdbcClient jdbc;

	final ListAppender<ILoggingEvent> logs = new ListAppender<>();

	final Logger logger = (Logger) LoggerFactory.getLogger("vosor.server");

	/** Mỗi test một IP, vì bộ đếm dùng chung trong context. */
	String ip;

	static int nextIp = 1;

	AccountFixtures fixtures;

	@BeforeEach
	void setUp() {
		ip = "198.51.100." + nextIp++;
		fixtures = new AccountFixtures(jdbc);
		logs.start();
		logger.addAppender(logs);
	}

	@AfterEach
	void detachAppender() {
		logger.detachAppender(logs);
	}

	@Test
	void eleventhLoginFromSameIpIsRejectedAcrossBothRealms() {
		for (int i = 0; i < 10; i++) {
			assertThat(login(i % 2 == 0 ? AUTH : ADMIN_AUTH, AccountFixtures.newEmail(), "sai", ip))
					.hasStatus(HttpStatus.UNAUTHORIZED);
		}

		MvcTestResult rejected = login(AUTH, fixtures.account("SPONSOR").email(), AccountFixtures.PASSWORD, ip);

		assertThat(rejected).hasStatus(HttpStatus.TOO_MANY_REQUESTS)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.hasPathSatisfying("$.code", v -> v.assertThat().isEqualTo("RATE_LIMITED"));
		assertThat(Integer.parseInt(rejected.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1, 60);
		assertThat(login(AUTH, AccountFixtures.newEmail(), "sai", "198.51.100.250"))
				.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void guestIsLimitedButLoggedInUserOnSameIpIsNot() {
		Cookie cookie = login(AUTH, fixtures.account("SPONSOR").email(), AccountFixtures.PASSWORD, ip).getResponse()
				.getCookie("vosor_session");
		for (int i = 0; i < 100; i++) {
			assertThat(me(new Cookie("vosor_session", "token-gia"))).hasStatus(HttpStatus.UNAUTHORIZED);
		}

		assertThat(me(new Cookie("vosor_session", "token-gia"))).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(me(cookie)).hasStatusOk();
	}

	@Test
	void loginLogsHaveOutcomeAndIpButNoSecrets() {
		Login account = fixtures.account("SPONSOR");
		login(AUTH, account.email(), "mat-khau-sai-1", ip);
		String token = login(AUTH, account.email(), AccountFixtures.PASSWORD, ip).getResponse()
				.getCookie("vosor_session").getValue();

		List<ILoggingEvent> events = eventsNamed("login");

		assertThat(events).extracting(event -> value(event, "outcome"))
				.containsExactly("invalid_credentials", "success");
		assertThat(events).allSatisfy(
				event -> assertThat(event.getMDCPropertyMap()).containsEntry("client_ip", ip));
		assertThat(value(events.get(1), "user_id")).isEqualTo(Long.toString(account.id()));
		assertThat(logs.list).allSatisfy(event -> assertThat(event.getFormattedMessage() + event.getKeyValuePairs())
				.doesNotContain("mat-khau-sai-1", AccountFixtures.PASSWORD, token, account.email()));
	}

	@Test
	void everyAdminWriteIsLogged() {
		Login admin = fixtures.admin();
		Cookie cookie = login(ADMIN_AUTH, admin.email(), AccountFixtures.PASSWORD, ip).getResponse()
				.getCookie("vosor_admin_session");

		assertThat(mvc.get().uri(ADMIN_AUTH + "/me").cookie(cookie)).hasStatusOk();
		assertThat(eventsNamed("admin_action")).isEmpty();

		assertThat(mvc.post().uri(ADMIN_AUTH + "/logout").cookie(cookie)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(eventsNamed("admin_action")).singleElement().satisfies(event -> {
			assertThat(value(event, "admin_id")).isEqualTo(Long.toString(admin.id()));
			assertThat(value(event, "action")).isEqualTo("POST " + ADMIN_AUTH + "/logout");
			assertThat(value(event, "status")).isEqualTo("204");
			assertThat(event.getMDCPropertyMap()).containsEntry("user", "ADMIN:" + admin.id());
		});
	}

	private MvcTestResult login(String authPath, String email, String password, String clientIp) {
		return mvc.post().uri(authPath + "/login").with(request -> {
			request.setRemoteAddr(clientIp);
			return request;
		}).contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password)).exchange();
	}

	private MvcTestResult me(Cookie cookie) {
		return mvc.get().uri(AUTH + "/me").with(request -> {
			request.setRemoteAddr(ip);
			return request;
		}).cookie(cookie).exchange();
	}

	private List<ILoggingEvent> eventsNamed(String name) {
		return logs.list.stream().filter(event -> name.equals(value(event, "event"))).toList();
	}

	private static String value(ILoggingEvent event, String key) {
		return event.getKeyValuePairs() == null ? null
				: event.getKeyValuePairs().stream().filter(pair -> pair.key.equals(key))
						.map(pair -> String.valueOf(pair.value)).findFirst().orElse(null);
	}

}

package vosor.server.common.web;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import vosor.server.common.SessionRealm;

import static org.assertj.core.api.Assertions.assertThat;

class DefaultSessionCookiesTests {

	@Test
	void productionCookieIsSecureAndSharedAcrossSubdomains() {
		var cookies = new DefaultSessionCookies(new SessionCookieProperties("brakenull.dev", true));

		assertThat(cookies.issue(SessionRealm.ORGANIZATION, "token", Duration.ofDays(7)).toString())
				.startsWith("vosor_session=token;")
				.contains("Domain=brakenull.dev", "Path=/", "Secure", "HttpOnly", "SameSite=Lax", "Max-Age=604800");
		// Trình duyệt chỉ xóa cookie khi Domain và Path trùng với lúc tạo
		assertThat(cookies.clear(SessionRealm.ADMIN).toString())
				.startsWith("vosor_admin_session=;")
				.contains("Domain=brakenull.dev", "Path=/", "Max-Age=0");
	}

	@Test
	void blankDomainMeansHostOnlyCookie() {
		var cookies = new DefaultSessionCookies(new SessionCookieProperties("", false));

		assertThat(cookies.issue(SessionRealm.ORGANIZATION, "token", Duration.ofDays(7)).toString())
				.doesNotContain("Domain", "Secure");
	}

}

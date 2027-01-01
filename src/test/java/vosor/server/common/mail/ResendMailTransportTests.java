package vosor.server.common.mail;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class ResendMailTransportTests {

	final RenderedEmail email = new RenderedEmail("Tiêu đề", "nội dung", "<p>nội dung</p>");

	final AtomicInteger requests = new AtomicInteger();

	HttpServer server;

	ResendMailTransport transport;

	volatile int status = 200;

	volatile String response = "{\"id\":\"49a3999c\"}";

	volatile String target;

	volatile Headers headers;

	volatile String body;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", exchange -> {
			requests.incrementAndGet();
			target = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
			headers = exchange.getRequestHeaders();
			body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().set("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
		server.start();
		transport = new ResendMailTransport("http://localhost:" + server.getAddress().getPort(), "re_test",
				"noreply@example.com");
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	@Test
	void sendsTextAndHtmlFromVosor() {
		transport.deliver("a@example.com", email);

		assertThat(target).isEqualTo("POST /emails");
		assertThat(headers.getFirst("Authorization")).isEqualTo("Bearer re_test");
		assertThat(headers.getFirst("User-Agent")).isEqualTo("vosor-server");
		assertThat(headers.getFirst("Content-Type")).startsWith("application/json");
		JsonNode expected = JsonMapper.shared().readTree("""
				{"from": "VOSOR <noreply@example.com>", "to": ["a@example.com"], "subject": "Tiêu đề",
				 "text": "nội dung", "html": "<p>nội dung</p>", "headers": {"Auto-Submitted": "auto-generated"}}
				""");
		assertThat(JsonMapper.shared().readTree(body)).isEqualTo(expected);
	}

	/** Người dùng không chèn thêm được người nhận hay header qua ô email. */
	@ParameterizedTest
	@ValueSource(strings = { "a@example.com, b@example.com", "a@example.com;b@example.com",
			"a@example.com\r\nBcc: b@example.com", "A <a@example.com>", "" })
	void rejectsAnythingButOneAddress(String to) {
		assertThatExceptionOfType(EmailDeliveryException.class).isThrownBy(() -> transport.deliver(to, email));

		assertThat(requests).hasValue(0);
	}

	@ParameterizedTest
	@ValueSource(ints = { 401, 403, 422, 429, 500 })
	void failureDoesNotExposeRecipientOrKey(int status) {
		this.status = status;
		response = "{\"statusCode\":%d,\"name\":\"some_error\",\"message\":\"a@example.com not allowed\"}"
				.formatted(status);

		assertThatExceptionOfType(EmailDeliveryException.class)
				.isThrownBy(() -> transport.deliver("a@example.com", email))
				.withMessageContaining(String.valueOf(status)).withMessageContaining("some_error").withNoCause()
				.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("a@example.com", "re_test"));
	}

	@Test
	void unreachableServerIsDeliveryFailure() {
		server.stop(0);

		assertThatExceptionOfType(EmailDeliveryException.class)
				.isThrownBy(() -> transport.deliver("a@example.com", email)).withNoCause();
	}

}

package vosor.server.common.payment;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import vosor.server.common.PaymentGateway.Callback;
import vosor.server.common.PaymentGateway.NewOrder;
import vosor.server.common.PaymentGateway.OrderState;
import vosor.server.common.PaymentGateway.Payment;
import vosor.server.common.PaymentGatewayException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class ZaloPayGatewayTests {

	static final NewOrder ORDER = new NewOrder("261227_abc", "sponsor-1", new BigDecimal("2000000"), "Khoản #1",
			Duration.ofMinutes(15));

	HttpServer server;

	ZaloPayGateway gateway;

	volatile String response;

	volatile int status = 200;

	volatile String path;

	volatile Map<String, String> form;

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/", exchange -> {
			path = exchange.getRequestURI().getPath();
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			form = Arrays.stream(body.split("&")).map(pair -> pair.split("=", 2))
					.collect(Collectors.toMap(pair -> pair[0],
							pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
			byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(status, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
		server.start();
		gateway = gateway(new ZaloPayProperties("2553", "key-1", "test-key-2", "https://api.test/callback"));
	}

	private ZaloPayGateway gateway(ZaloPayProperties properties) {
		return new ZaloPayGateway(properties, "http://localhost:" + server.getAddress().getPort() + "/v2");
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	/** RFC 4231, trường hợp 2. */
	@Test
	void hmacMatchesStandardVector() {
		assertThat(ZaloPayGateway.hmac("Jefe", "what do ya want for nothing?"))
				.isEqualTo("5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
	}

	@Test
	void createsSignedOrder() {
		response = "{\"return_code\":1,\"order_url\":\"https://qcgateway.zalopay.vn/openinapp?order=x\"}";

		assertThat(gateway.createOrder(ORDER)).isEqualTo("https://qcgateway.zalopay.vn/openinapp?order=x");

		assertThat(path).isEqualTo("/v2/create");
		assertThat(form).containsEntry("app_id", "2553").containsEntry("app_trans_id", "261227_abc")
				.containsEntry("app_user", "sponsor-1").containsEntry("amount", "2000000")
				.containsEntry("description", "Khoản #1").containsEntry("expire_duration_seconds", "900")
				.containsEntry("item", "[]").containsEntry("embed_data", "{}")
				.containsEntry("callback_url", "https://api.test/callback").containsEntry("mac", ZaloPayGateway.hmac(
						"key-1", "2553|261227_abc|sponsor-1|2000000|" + form.get("app_time") + "|{}|[]"));
	}

	@Test
	void rejectedOrUnreadableOrderFails() {
		for (String body : new String[] { "{\"return_code\":2,\"sub_return_code\":-68}", "{\"return_code\":1}",
				"<html>", "" }) {
			response = body;
			assertThatExceptionOfType(PaymentGatewayException.class).isThrownBy(() -> gateway.createOrder(ORDER));
		}
		response = "{}";
		status = 500;
		assertThatExceptionOfType(PaymentGatewayException.class).isThrownBy(() -> gateway.createOrder(ORDER));
	}

	@ParameterizedTest
	@CsvSource({ "3, 0, true, PROCESSING", "3, 0, false, UNPAID", "2, -54, false, EXPIRED",
			"2, -54, true, EXPIRED", "2, -101, false, FAILED",
			"2, -217, false, FAILED" })
	void readsOrderState(int code, int subCode, boolean processing, OrderState.Status expected) {
		response = "{\"return_code\":%d,\"sub_return_code\":%d,\"is_processing\":%s}".formatted(code, subCode,
				processing);

		assertThat(gateway.query("261227_abc")).isEqualTo(new OrderState(expected, null));
		assertThat(path).isEqualTo("/v2/query");
		assertThat(form).containsEntry("mac", ZaloPayGateway.hmac("key-1", "2553|261227_abc|key-1"));
	}

	@Test
	void readsPaidOrder() {
		response = "{\"return_code\":1,\"amount\":2000000,\"zp_trans_id\":261227000000123}";

		assertThat(gateway.query("261227_abc")).isEqualTo(new OrderState(OrderState.Status.PAID,
				new Payment("261227_abc", BigDecimal.valueOf(2_000_000), "261227000000123")));
	}

	/** Không được suy ra đơn hỏng khi ZaloPay chưa trả lời dứt khoát. */
	@ParameterizedTest
	@ValueSource(strings = { "{\"return_code\":2,\"sub_return_code\":-500}",
			"{\"return_code\":2,\"sub_return_code\":-402}", "{\"return_code\":1}", "{}", "[]", "x" })
	void inconclusiveQueryFails(String body) {
		response = body;
		assertThatExceptionOfType(PaymentGatewayException.class).isThrownBy(() -> gateway.query("261227_abc"));
	}

	@Test
	void verifiesCallback() {
		String valid = FakePaymentGateway.callback("261227_abc", 5000, 99);
		assertThat(gateway.readCallback(valid)).isEqualTo(
				new Callback(true, new Payment("261227_abc", BigDecimal.valueOf(5000), "99")));

		for (String body : new String[] { valid.replace("5000", "9000"), "", "x", "null", "[]", "{}",
				"{\"data\":\"{}\",\"mac\":\"\",\"type\":1}" }) {
			assertThat(gateway.readCallback(body)).isEqualTo(new Callback(false, null));
		}
		for (String body : new String[] { FakePaymentGateway.callback("{}", 1), FakePaymentGateway.callback("x", 1),
				FakePaymentGateway.callback("{\"app_id\":1,\"app_trans_id\":\"a\",\"amount\":1,\"zp_trans_id\":1}", 1),
				FakePaymentGateway.callback("{\"app_id\":2553,\"app_trans_id\":\"a\"}", 1),
				FakePaymentGateway.callback("{\"app_id\":2553,\"app_trans_id\":\"a\"}", 2) }) {
			assertThat(gateway.readCallback(body)).isEqualTo(new Callback(true, null));
		}
	}

	@Test
	void withoutKeysNothingIsAccepted() {
		ZaloPayGateway unconfigured = gateway(new ZaloPayProperties("", "", "", ""));

		assertThatExceptionOfType(PaymentGatewayException.class).isThrownBy(() -> unconfigured.createOrder(ORDER))
				.withMessageContaining("ZALOPAY_KEY1");
		assertThat(unconfigured.readCallback(FakePaymentGateway.callback("a", 1, 1)).authentic()).isFalse();
	}

	@Test
	void keysAreNotPrinted() {
		assertThat(new ZaloPayProperties("2553", "bi-mat-1", "bi-mat-2", null).toString()).doesNotContain("bi-mat");
	}

}

package vosor.server.common.payment;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import vosor.server.common.PaymentGateway.NewOrder;
import vosor.server.common.PaymentGateway.OrderState;

import static org.assertj.core.api.Assertions.assertThat;

/** Gọi ZaloPay Sandbox thật; tự bỏ qua khi không có {@code ZALOPAY_*} trong biến môi trường. */
@EnabledIfEnvironmentVariable(named = "ZALOPAY_KEY1", matches = ".+")
class ZaloPayIntegrationTests {

	@Test
	void createsAndQueriesUnpaidOrder() {
		ZaloPayGateway gateway = new ZaloPayGateway(new ZaloPayProperties(System.getenv("ZALOPAY_APP_ID"),
				System.getenv("ZALOPAY_KEY1"), System.getenv("ZALOPAY_KEY2"), null),
				"https://sb-openapi.zalopay.vn/v2");
		String code = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).format(DateTimeFormatter.ofPattern("yyMMdd")) + "_"
				+ UUID.randomUUID().toString().replace("-", "");

		assertThat(gateway.createOrder(new NewOrder(code, "test", new BigDecimal(10_000), "Test",
				Duration.ofMinutes(15)))).startsWith("https://");
		// Sandbox trả is_processing = true cho cả đơn còn hạn chưa ai trả, nên không phân biệt được hai trạng thái này
		assertThat(gateway.query(code).status()).isIn(OrderState.Status.UNPAID, OrderState.Status.PROCESSING);
	}

}

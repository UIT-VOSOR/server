package vosor.server.common.payment;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Thay lời gọi ra ZaloPay bằng {@link FakePaymentGateway}; callback vẫn được kiểm tra chữ ký thật. */
@TestConfiguration(proxyBeanMethods = false)
public class FakePaymentConfiguration {

	static final ZaloPayProperties PROPERTIES = new ZaloPayProperties("2553", "test-key-1", "test-key-2", null);

	@Bean
	@Primary
	FakePaymentGateway fakePaymentGateway() {
		return new FakePaymentGateway(new ZaloPayGateway(PROPERTIES, "http://localhost:1"));
	}

}

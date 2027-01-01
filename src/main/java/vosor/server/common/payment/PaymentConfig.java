package vosor.server.common.payment;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vosor.server.common.PaymentGateway;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ZaloPayProperties.class)
class PaymentConfig {

	/** Chỉ môi trường Sandbox (C-INT-01), nên địa chỉ không phải là cấu hình. */
	private static final String SANDBOX_URL = "https://sb-openapi.zalopay.vn/v2";

	@Bean
	PaymentGateway zaloPayGateway(ZaloPayProperties properties) {
		return new ZaloPayGateway(properties, SANDBOX_URL);
	}

}

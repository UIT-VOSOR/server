package vosor.server.common.mail;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Giữ email trong bộ nhớ khi chạy {@code @SpringBootTest}: thêm {@code @Import(FakeMailConfiguration.class)}, rồi inject
 * {@link InMemoryMailTransport} để đọc email đã gửi.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeMailConfiguration {

	@Bean
	@Primary
	InMemoryMailTransport inMemoryMailTransport() {
		return new InMemoryMailTransport();
	}

}

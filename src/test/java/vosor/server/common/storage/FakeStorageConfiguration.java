package vosor.server.common.storage;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Thay R2 bằng {@link InMemoryObjectStore} trong {@code @SpringBootTest}: thêm
 * {@code @Import(FakeStorageConfiguration.class)}, rồi inject {@code InMemoryObjectStore} để giả lập client tải file.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeStorageConfiguration {

	@Bean
	@Primary
	InMemoryObjectStore inMemoryObjectStore() {
		return new InMemoryObjectStore();
	}

}

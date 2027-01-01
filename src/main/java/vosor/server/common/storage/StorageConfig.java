package vosor.server.common.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vosor.server.common.FileStorage;

/** Kho file: quy tắc chung ở {@link DefaultFileStorage}, nhà cung cấp là Cloudflare R2. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(R2Properties.class)
class StorageConfig {

	@Bean
	ObjectStore r2ObjectStore(R2Properties properties) {
		return new R2ObjectStore(properties);
	}

	@Bean
	FileStorage fileStorage(ObjectStore objectStore) {
		return new DefaultFileStorage(objectStore);
	}

}

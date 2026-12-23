package vosor.server.common.scheduling;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Hạ tầng tác vụ định kỳ: bật {@code @Scheduled}. Thread pool của scheduler cấu hình ở
 * {@code spring.task.scheduling}.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(SchedulingProperties.class)
class SchedulingConfig {

}

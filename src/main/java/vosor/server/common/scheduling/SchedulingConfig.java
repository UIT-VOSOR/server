package vosor.server.common.scheduling;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Hạ tầng tác vụ định kỳ: bật {@code @Scheduled}. Thread pool của scheduler cấu hình ở
 * {@code spring.task.scheduling}.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(SchedulingProperties.class)
class SchedulingConfig {

	/**
	 * Khai báo tường minh vì STOMP có {@code TaskScheduler} riêng (heartbeat), làm Spring Boot không tự tạo bean này;
	 * khi đó job sẽ chạy trên scheduler của STOMP và mất cấu hình {@code spring.task.scheduling}.
	 */
	@Bean
	ThreadPoolTaskScheduler taskScheduler(ThreadPoolTaskSchedulerBuilder builder) {
		return builder.build();
	}

}

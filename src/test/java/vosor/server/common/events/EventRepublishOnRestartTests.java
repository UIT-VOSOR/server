package vosor.server.common.events;

import java.time.Duration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import vosor.server.ServerApplication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Khởi động ứng dụng hai lần trên cùng một CSDL: lần đầu listener lỗi nên publication chưa hoàn tất;
 * lần sau ứng dụng tự phát lại publication đó (republish-outstanding-events-on-restart) và hoàn tất nó.
 */
class EventRepublishOnRestartTests {

	static final PostgreSQLContainer postgres = new PostgreSQLContainer(
			DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

	@BeforeAll
	static void startDatabase() {
		postgres.start();
	}

	@AfterAll
	static void stopDatabase() {
		postgres.stop();
	}

	@AfterEach
	void resetListener() {
		SampleEventListener.reset();
	}

	@Test
	void republishesIncompletePublicationsOnRestart() {
		SampleEvent event = SampleEvent.random();

		SampleEventListener.failing.set(true);
		try (ConfigurableApplicationContext first = startApplication()) {
			first.getBean(TransactionTemplate.class)
					.executeWithoutResult(status -> first.publishEvent(event));

			JdbcClient jdbc = first.getBean(JdbcClient.class);
			await().atMost(Duration.ofSeconds(10))
					.until(() -> incompletePublicationCount(jdbc, event) == 1 && failedPublicationCount(jdbc, event) == 1);
		}
		assertThat(SampleEventListener.received).doesNotContain(event);

		SampleEventListener.failing.set(false);
		try (ConfigurableApplicationContext second = startApplication()) {
			JdbcClient jdbc = second.getBean(JdbcClient.class);
			await().atMost(Duration.ofSeconds(10))
					.until(() -> incompletePublicationCount(jdbc, event) == 0);
			assertThat(SampleEventListener.received).contains(event);
		}
	}

	private static ConfigurableApplicationContext startApplication() {
		// Truyền dạng tham số dòng lệnh để ưu tiên hơn datasource của profile dev
		return new SpringApplicationBuilder(ServerApplication.class, ListenerConfiguration.class)
				.run("--spring.datasource.url=" + postgres.getJdbcUrl(),
						"--spring.datasource.username=" + postgres.getUsername(),
						"--spring.datasource.password=" + postgres.getPassword(),
						"--server.port=0");
	}

	private static long incompletePublicationCount(JdbcClient jdbc, SampleEvent event) {
		return jdbc.sql("select count(*) from event_publication where serialized_event like ? and completion_date is null")
				.param("%" + event.id() + "%").query(Long.class).single();
	}

	private static long failedPublicationCount(JdbcClient jdbc, SampleEvent event) {
		return jdbc.sql("select count(*) from event_publication where serialized_event like ? and status = 'FAILED'")
				.param("%" + event.id() + "%").query(Long.class).single();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class ListenerConfiguration {

		@Bean
		SampleEventListener sampleEventListener() {
			return new SampleEventListener();
		}

	}

}

package vosor.server.common.events;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.TestcontainersConfiguration;
import vosor.server.common.EmailMessage.PasswordReset;
import vosor.server.common.EmailSender;
import vosor.server.common.mail.FakeMailConfiguration;
import vosor.server.common.mail.InMemoryMailTransport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.awaitility.Awaitility.await;

/** Đường đi đầy đủ của một email: sự kiện, listener, gửi lỗi, thử lại có giới hạn. Job được gọi tay. */
@SpringBootTest(properties = { "vosor.events.retry.cron=-", "vosor.events.retry.max-attempts=3",
		"vosor.events.retry.initial-delay=0s" })
@Import({ TestcontainersConfiguration.class, FakeMailConfiguration.class })
class EmailRetryTests {

	@Autowired
	FailedEventRetryJob job;

	@Autowired
	InMemoryMailTransport mails;

	@Autowired
	EmailSender emails;

	@Autowired
	TransactionTemplate transactions;

	@Autowired
	ApplicationEventPublisher publisher;

	@Autowired
	JdbcClient jdbc;

	record EmailRequestedEvent(UUID id) {

		String to() {
			return id + "@example.com";
		}

	}

	@Test
	void retriesUntilSentAndSendsOnce() {
		mails.failNext(2);
		EmailRequestedEvent event = publish();

		awaitState(event, "FAILED", 1);
		job.retry();
		awaitState(event, "FAILED", 2);
		job.retry();
		awaitState(event, "COMPLETED", 3);
		job.retry();

		assertThat(mails.sentTo(event.to())).hasSize(1);
	}

	@Test
	void givesUpAfterMaxAttempts() {
		mails.failNext(3);
		EmailRequestedEvent event = publish();

		awaitState(event, "FAILED", 1);
		job.retry();
		awaitState(event, "FAILED", 2);
		job.retry();
		awaitState(event, "FAILED", 3);
		job.retry();
		awaitState(event, "ABANDONED", 3);
		job.retry();

		awaitState(event, "ABANDONED", 3);
		assertThat(mails.sentTo(event.to())).isEmpty();
	}

	@Test
	void refusesToSendInsideTransaction() {
		assertThatIllegalStateException().isThrownBy(() -> transactions.executeWithoutResult(
				status -> emails.send(new PasswordReset("a@example.com", "token"))))
				.withMessageContaining("NOT_SUPPORTED");
	}

	private EmailRequestedEvent publish() {
		EmailRequestedEvent event = new EmailRequestedEvent(UUID.randomUUID());
		transactions.executeWithoutResult(status -> publisher.publishEvent(event));
		return event;
	}

	private void awaitState(EmailRequestedEvent event, String status, int attempts) {
		await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbc.sql("""
				select status || ' ' || completion_attempts from event_publication where serialized_event like ?
				""").param("%" + event.id() + "%").query(String.class).single()).isEqualTo(status + " " + attempts));
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class ListenerConfiguration {

		@Bean
		EmailListener emailListener(EmailSender emails) {
			return new EmailListener(emails);
		}

	}

	static class EmailListener {

		private final EmailSender emails;

		EmailListener(EmailSender emails) {
			this.emails = emails;
		}

		@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
		void on(EmailRequestedEvent event) {
			emails.send(new PasswordReset(event.to(), "token"));
		}

	}

}

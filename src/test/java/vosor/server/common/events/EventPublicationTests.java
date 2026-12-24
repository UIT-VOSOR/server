package vosor.server.common.events;

import java.util.Collection;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.Scenario;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.TestcontainersConfiguration;
import vosor.server.common.SessionAuthenticator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm thử tích hợp event publication registry (JPA) bằng Scenario API: sự kiện được ghi cùng giao dịch
 * nghiệp vụ, đánh dấu hoàn tất khi listener chạy xong, và được phát lại khi listener từng lỗi.
 */
@ApplicationModuleTest
@Import(TestcontainersConfiguration.class)
class EventPublicationTests {

	/** Module account (không được nạp trong test này) cài đặt; chuỗi filter bảo mật của common cần. */
	@MockitoBean
	SessionAuthenticator sessionAuthenticator;

	@Autowired
	CompletedEventPublications completed;

	@Autowired
	IncompleteEventPublications incomplete;

	@Autowired
	TransactionTemplate transactions;

	@Autowired
	ApplicationEventPublisher publisher;

	@Autowired
	JdbcClient jdbc;

	@AfterEach
	void resetListener() {
		SampleEventListener.reset();
	}

	@Test
	void completesPublicationOnceListenerSucceeds(Scenario scenario) {
		SampleEvent event = SampleEvent.random();

		scenario.publish(event)
				.andWaitForStateChange(() -> completedPublicationsOf(event), publications -> !publications.isEmpty())
				.andVerify(publications -> {
					assertThat(SampleEventListener.received).contains(event);
					assertThat(publications).singleElement()
							.satisfies(publication -> assertThat(publication.getCompletionDate()).isPresent());
				});
	}

	@Test
	void keepsPublicationIncompleteWhenListenerFailsAndResubmitsIt(Scenario scenario) {
		SampleEventListener.failing.set(true);
		SampleEvent event = SampleEvent.random();

		scenario.publish(event)
				.andWaitForStateChange(() -> failedPublicationCount(event), count -> count > 0)
				.andVerify(count -> assertThat(completedPublicationsOf(event)).isEmpty());

		SampleEventListener.failing.set(false);

		scenario.stimulate(() -> incomplete.resubmitIncompletePublications(p -> event.equals(p.getEvent())))
				.andWaitForStateChange(() -> completedPublicationsOf(event), publications -> !publications.isEmpty())
				.andVerify(publications -> assertThat(SampleEventListener.received).contains(event));
	}

	@Test
	void doesNotPublishWhenBusinessTransactionRollsBack() {
		SampleEvent event = SampleEvent.random();

		transactions.executeWithoutResult(status -> {
			publisher.publishEvent(event);
			status.setRollbackOnly();
		});

		assertThat(storedPublicationCount(event)).isZero();
		assertThat(SampleEventListener.received).doesNotContain(event);
	}

	private Collection<? extends EventPublication> completedPublicationsOf(SampleEvent event) {
		return completed.findAll().stream().filter(p -> event.equals(p.getEvent())).toList();
	}

	private long failedPublicationCount(SampleEvent event) {
		return jdbc.sql("""
				select count(*) from event_publication
				where serialized_event like ? and completion_date is null and status = 'FAILED'
				""").param("%" + event.id() + "%").query(Long.class).single();
	}

	private long storedPublicationCount(SampleEvent event) {
		return jdbc.sql("select count(*) from event_publication where serialized_event like ?")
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

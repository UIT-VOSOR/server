package vosor.server.common.events;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.modulith.events.AbandonPolicy;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.common.ScheduledJobRunner;

/**
 * Phát lại các sự kiện mà listener xử lý lỗi, giãn cách tăng dần. Hết lượt thì chuyển sang {@code ABANDONED}: không phát
 * lại nữa, kể cả khi khởi động lại, nhưng vẫn giữ bản ghi để xử lý tay.
 */
@Component
@EnableConfigurationProperties(EventRetryProperties.class)
class FailedEventRetryJob {

	static final String JOB_NAME = "common.retry-failed-events";

	private static final Logger log = LoggerFactory.getLogger(FailedEventRetryJob.class);

	/** Đọc đủ nhiều để các sự kiện còn đang chờ không che mất sự kiện đã đến lượt. */
	private static final int BATCH_SIZE = 1000;

	private final FailedEventPublications failed;

	private final ScheduledJobRunner jobs;

	private final EventRetryProperties properties;

	FailedEventRetryJob(FailedEventPublications failed, ScheduledJobRunner jobs, EventRetryProperties properties) {
		this.failed = failed;
		this.jobs = jobs;
		this.properties = properties;
	}

	@Scheduled(cron = "${vosor.events.retry.cron}", zone = "${vosor.scheduling.zone}")
	void retry() {
		jobs.run(JOB_NAME, () -> {
			failed.applyAbandonPolicy(this::abandonIfExhausted);
			Instant now = Instant.now();
			failed.resubmit(ResubmissionOptions.defaults().withBatchSize(BATCH_SIZE).withMaxInFlight(BATCH_SIZE)
					.withFilter(publication -> isDue(publication, now)));
		});
	}

	private AbandonPolicy.Decision abandonIfExhausted(EventPublication publication) {
		if (!properties.isExhausted(publication)) {
			return AbandonPolicy.Decision.RETAIN;
		}
		log.atError()
				.addKeyValue("event", "event_abandoned")
				.addKeyValue("publication_id", publication.getIdentifier())
				.addKeyValue("event_type", publication.getEvent().getClass().getSimpleName())
				.addKeyValue("attempts", publication.getCompletionAttempts())
				.log("Bỏ sự kiện {} sau {} lần xử lý lỗi", publication.getIdentifier(),
						publication.getCompletionAttempts());
		return AbandonPolicy.Decision.ABANDON;
	}

	private boolean isDue(EventPublication publication, Instant now) {
		return !publication.getLastPublicationDate()
				.plus(properties.delayAfter(publication.getCompletionAttempts())).isAfter(now);
	}

}

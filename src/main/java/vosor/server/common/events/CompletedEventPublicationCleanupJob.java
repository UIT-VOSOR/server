package vosor.server.common.events;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.common.ScheduledJobRunner;

/**
 * Dọn định kỳ các bản ghi {@code event_publication} đã hoàn tất quá thời gian lưu giữ
 * ({@code vosor.events.completed-retention}). Bản ghi chưa hoàn tất không bao giờ bị xóa ở đây.
 */
@Component
class CompletedEventPublicationCleanupJob {

	static final String JOB_NAME = "common.cleanup-completed-event-publications";

	private final CompletedEventPublications completed;

	private final ScheduledJobRunner jobs;

	private final Duration retention;

	CompletedEventPublicationCleanupJob(CompletedEventPublications completed, ScheduledJobRunner jobs,
			@Value("${vosor.events.completed-retention}") Duration retention) {
		this.completed = completed;
		this.jobs = jobs;
		this.retention = retention;
	}

	@Scheduled(cron = "${vosor.events.cleanup-cron}", zone = "${vosor.scheduling.zone}")
	void cleanUp() {
		jobs.run(JOB_NAME, () -> completed.deletePublicationsOlderThan(retention));
	}

}

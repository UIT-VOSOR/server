package vosor.server.postreport.adapter.in.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.common.ScheduledJobRunner;
import vosor.server.postreport.application.PostReportOpeningService;

/** Mở bù Post-report cho Negotiate đã nhận đủ checklist trước khi có module này, hoặc sự kiện đã bị bỏ sau nhiều lần lỗi. */
@Component
class OpenMissingPostReportsJob {

	private final ScheduledJobRunner jobs;

	private final PostReportOpeningService opening;

	OpenMissingPostReportsJob(ScheduledJobRunner jobs, PostReportOpeningService opening) {
		this.jobs = jobs;
		this.opening = opening;
	}

	@Scheduled(cron = "${vosor.post-report.open-missing-cron}", zone = "${vosor.scheduling.zone}")
	void openMissingPostReports() {
		jobs.run("postreport.open-missing", opening::openMissing);
	}

}

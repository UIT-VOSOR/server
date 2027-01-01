package vosor.server.account.adapter.in.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.account.application.SanctionService;
import vosor.server.common.ScheduledJobRunner;

/** Đưa tài khoản về Bình thường khi mọi cảnh cáo đã hết hạn (BR34, UC37-BR2). */
@Component
class WarningExpiryJob {

	private final ScheduledJobRunner jobs;

	private final SanctionService sanctions;

	WarningExpiryJob(ScheduledJobRunner jobs, SanctionService sanctions) {
		this.jobs = jobs;
		this.sanctions = sanctions;
	}

	@Scheduled(cron = "${vosor.auth.warning-expiry-cron}", zone = "${vosor.scheduling.zone}")
	void clearExpiredWarnings() {
		jobs.run("account.clear-expired-warnings", sanctions::clearExpiredWarnings);
	}

}

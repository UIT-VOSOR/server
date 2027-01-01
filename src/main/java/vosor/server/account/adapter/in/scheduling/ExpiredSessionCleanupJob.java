package vosor.server.account.adapter.in.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.account.application.SessionService;
import vosor.server.common.ScheduledJobRunner;

/** Dọn định kỳ phiên đăng nhập hết hạn. Phiên hết hạn đã bị từ chối từ trước, job chỉ giải phóng chỗ. */
@Component
class ExpiredSessionCleanupJob {

	private final ScheduledJobRunner jobs;

	private final SessionService sessions;

	ExpiredSessionCleanupJob(ScheduledJobRunner jobs, SessionService sessions) {
		this.jobs = jobs;
		this.sessions = sessions;
	}

	@Scheduled(cron = "${vosor.auth.session-cleanup-cron}", zone = "${vosor.scheduling.zone}")
	void cleanUp() {
		jobs.run("account.cleanup-expired-login-sessions", sessions::discardExpired);
	}

}

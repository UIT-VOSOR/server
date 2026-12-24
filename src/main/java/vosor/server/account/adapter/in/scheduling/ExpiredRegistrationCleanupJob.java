package vosor.server.account.adapter.in.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.account.application.RegistrationService;
import vosor.server.common.ScheduledJobRunner;

/** Xóa định kỳ tài khoản không xác thực email trước khi link hết hạn, để email đăng ký lại được. */
@Component
class ExpiredRegistrationCleanupJob {

	private final ScheduledJobRunner jobs;

	private final RegistrationService registration;

	ExpiredRegistrationCleanupJob(ScheduledJobRunner jobs, RegistrationService registration) {
		this.jobs = jobs;
		this.registration = registration;
	}

	@Scheduled(cron = "${vosor.auth.registration-cleanup-cron}", zone = "${vosor.scheduling.zone}")
	void cleanUp() {
		jobs.run("account.cleanup-expired-registrations", registration::discardExpired);
	}

}

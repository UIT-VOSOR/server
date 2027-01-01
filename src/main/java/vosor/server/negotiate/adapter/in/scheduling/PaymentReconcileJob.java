package vosor.server.negotiate.adapter.in.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.common.ScheduledJobRunner;
import vosor.server.negotiate.application.PaymentService;

/** Truy vấn đơn thanh toán hết hạn mà chưa có callback (UC30-BR7). */
@Component
class PaymentReconcileJob {

	private final ScheduledJobRunner jobs;

	private final PaymentService payments;

	PaymentReconcileJob(ScheduledJobRunner jobs, PaymentService payments) {
		this.jobs = jobs;
		this.payments = payments;
	}

	@Scheduled(cron = "${vosor.payment.reconcile-cron}", zone = "${vosor.scheduling.zone}")
	void reconcileExpiredOrders() {
		jobs.run("negotiate.reconcile-expired-payments", payments::reconcileExpired);
	}

}

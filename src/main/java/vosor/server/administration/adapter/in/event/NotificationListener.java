package vosor.server.administration.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import vosor.server.account.AccountBlockedEvent;
import vosor.server.account.AccountUnblockedEvent;
import vosor.server.account.AccountWarnedEvent;
import vosor.server.account.VerificationReviewedEvent;
import vosor.server.account.WarningRemovedEvent;
import vosor.server.administration.ReportHandledEvent;
import vosor.server.administration.application.EventNotificationService;
import vosor.server.marketplace.RequestSentEvent;
import vosor.server.marketplace.RequestsMatchedEvent;
import vosor.server.negotiate.ConversationUnreadEvent;
import vosor.server.negotiate.NegotiateDecisionChangedEvent;
import vosor.server.negotiate.NegotiateStatusChangedEvent;
import vosor.server.negotiate.NegotiateUpdatedEvent;
import vosor.server.negotiate.PaymentReceivedEvent;
import vosor.server.postreport.PostReportOpenedEvent;
import vosor.server.postreport.ReviewFormPublishedEvent;

/** Tạo thông báo sau khi giao dịch nghiệp vụ đã commit; lỗi thì sự kiện được phát lại (ASR-15). */
@Component
class NotificationListener {

	private final EventNotificationService notifications;

	NotificationListener(EventNotificationService notifications) {
		this.notifications = notifications;
	}

	@ApplicationModuleListener
	void on(RequestSentEvent event) {
		notifications.requestSent(event);
	}

	@ApplicationModuleListener
	void on(RequestsMatchedEvent event) {
		notifications.requestsMatched(event);
	}

	@ApplicationModuleListener
	void on(ConversationUnreadEvent event) {
		notifications.conversationUnread(event);
	}

	@ApplicationModuleListener
	void on(NegotiateDecisionChangedEvent event) {
		notifications.negotiateDecisionChanged(event);
	}

	@ApplicationModuleListener
	void on(NegotiateUpdatedEvent event) {
		notifications.negotiateUpdated(event);
	}

	@ApplicationModuleListener
	void on(PaymentReceivedEvent event) {
		notifications.paymentReceived(event);
	}

	@ApplicationModuleListener
	void on(NegotiateStatusChangedEvent event) {
		notifications.negotiateStatusChanged(event);
	}

	@ApplicationModuleListener
	void on(PostReportOpenedEvent event) {
		notifications.postReportOpened(event);
	}

	@ApplicationModuleListener
	void on(ReviewFormPublishedEvent event) {
		notifications.reviewFormPublished(event);
	}

	@ApplicationModuleListener
	void on(VerificationReviewedEvent event) {
		notifications.verificationReviewed(event);
	}

	@ApplicationModuleListener
	void on(AccountWarnedEvent event) {
		notifications.accountWarned(event);
	}

	@ApplicationModuleListener
	void on(WarningRemovedEvent event) {
		notifications.warningRemoved(event);
	}

	@ApplicationModuleListener
	void on(AccountBlockedEvent event) {
		notifications.accountBlocked(event);
	}

	@ApplicationModuleListener
	void on(AccountUnblockedEvent event) {
		notifications.accountUnblocked(event);
	}

	@ApplicationModuleListener
	void on(ReportHandledEvent event) {
		notifications.reportHandled(event);
	}

}

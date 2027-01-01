package vosor.server.account.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

import vosor.server.account.AccountRegisteredEvent;
import vosor.server.account.PasswordResetRequestedEvent;
import vosor.server.account.VerificationLinkRequestedEvent;
import vosor.server.account.VerificationReviewedEvent;
import vosor.server.account.application.AccountEmailService;

/** Gửi email của tài khoản sau khi giao dịch nghiệp vụ đã commit; lỗi thì sự kiện được phát lại. */
@Component
class AccountEmailListener {

	private final AccountEmailService emails;

	AccountEmailListener(AccountEmailService emails) {
		this.emails = emails;
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(AccountRegisteredEvent event) {
		emails.sendVerificationLink(event.accountId());
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(VerificationLinkRequestedEvent event) {
		emails.sendVerificationLink(event.accountId());
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(PasswordResetRequestedEvent event) {
		emails.sendPasswordResetLink(event.accountId());
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(VerificationReviewedEvent event) {
		emails.sendVerificationResult(event.accountId(), event.status(), event.denyReason());
	}

}

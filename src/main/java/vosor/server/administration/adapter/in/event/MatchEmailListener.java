package vosor.server.administration.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

import vosor.server.administration.application.MatchEmailService;
import vosor.server.marketplace.RequestsMatchedEvent;

/** Mỗi bên một listener, để khi gửi cho một bên bị lỗi thì lần thử lại không gửi trùng cho bên kia. */
@Component
class MatchEmailListener {

	private final MatchEmailService emails;

	MatchEmailListener(MatchEmailService emails) {
		this.emails = emails;
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void emailVolunteer(RequestsMatchedEvent event) {
		emails.send(event.volunteerAccountId(), event.sponsorAccountId(), event.proposalId());
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void emailSponsor(RequestsMatchedEvent event) {
		emails.send(event.sponsorAccountId(), event.volunteerAccountId(), event.proposalId());
	}

}

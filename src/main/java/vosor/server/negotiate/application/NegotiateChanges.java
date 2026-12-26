package vosor.server.negotiate.application;

import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import vosor.server.common.AuthenticatedUser;
import vosor.server.negotiate.NegotiateUpdatedEvent;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.negotiate.domain.Negotiate;
import vosor.server.negotiate.domain.NegotiateState;

/** Phần chung khi nội dung Negotiate thay đổi. Gọi trong giao dịch đã khóa Negotiate. */
@Component
class NegotiateChanges {

	private final NegotiateRepository negotiates;

	private final NegotiateAccess access;

	private final ApplicationEventPublisher events;

	NegotiateChanges(NegotiateRepository negotiates, NegotiateAccess access, ApplicationEventPublisher events) {
		this.negotiates = negotiates;
		this.access = access;
		this.events = events;
	}

	/** Hạn hoàn tất hoặc checklist vừa đổi: lựa chọn Ký theo nội dung cũ không còn hiệu lực (BR28). */
	void undoSign(Negotiate negotiate) {
		NegotiateState state = negotiate.state().withoutSign();
		if (!state.equals(negotiate.state())) {
			negotiates.updateDecisions(negotiate.id(), state.volunteerDecision(), state.sponsorDecision());
		}
	}

	void notifyPartner(AuthenticatedUser user, Negotiate negotiate, NegotiateUpdatedEvent.Change change) {
		events.publishEvent(new NegotiateUpdatedEvent(UUID.randomUUID(), negotiate.id(), negotiate.proposalId(),
				access.partnerAccountId(user, negotiate), change));
	}

}

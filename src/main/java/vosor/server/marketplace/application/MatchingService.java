package vosor.server.marketplace.application;

import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.common.BusinessException;
import vosor.server.marketplace.RequestDirection;
import vosor.server.marketplace.RequestSentEvent;
import vosor.server.marketplace.RequestsMatchedEvent;
import vosor.server.marketplace.application.port.ConnectionRequestRepository;
import vosor.server.marketplace.domain.RequestSource;
import vosor.server.negotiate.NegotiateOpening;
import vosor.server.negotiate.NegotiateParties;
import vosor.server.negotiate.NegotiateStatus;

/**
 * Lưu yêu cầu và ghép đôi P–S trong cùng giao dịch (BR06, BR20, AD-04). Dùng chung cho mọi nơi gửi yêu cầu; bên gọi
 * kiểm tra trước quyền xem nguồn và phần đính kèm.
 */
@Service
class MatchingService {

	private final ConnectionRequestRepository requests;

	private final NegotiateOpening negotiates;

	private final ApplicationEventPublisher events;

	MatchingService(ConnectionRequestRepository requests, NegotiateOpening negotiates,
			ApplicationEventPublisher events) {
		this.requests = requests;
		this.negotiates = negotiates;
		this.events = events;
	}

	/** @param packageIds các Package kèm Interest; rỗng với Apply */
	@Transactional(propagation = Propagation.MANDATORY)
	SentRequest send(RequestDirection direction, long proposalId, Organization volunteer, Organization sponsor,
			RequestSource source, Set<Long> packageIds) {
		long sponsorId = sponsor.portfolioId();
		requests.lockPair(proposalId, sponsorId);
		negotiates.findStatus(proposalId, sponsorId).ifPresent(MatchingService::rejectExisting);

		requests.deleteUnmatched(proposalId, sponsorId, direction);
		long requestId = requests.create(proposalId, sponsorId, direction, source, packageIds);
		boolean fromVolunteer = direction == RequestDirection.APPLY;
		events.publishEvent(new RequestSentEvent(requestId, direction, proposalId,
				(fromVolunteer ? volunteer : sponsor).accountId(), (fromVolunteer ? sponsor : volunteer).accountId()));

		if (!requests.exists(proposalId, sponsorId, direction.opposite())) {
			return new SentRequest(requestId, direction, null);
		}
		long negotiateId = negotiates.open(new NegotiateParties(proposalId, volunteer.portfolioId(),
				volunteer.accountId(), sponsorId, sponsor.accountId()));
		requests.markMatched(proposalId, sponsorId, negotiateId);
		events.publishEvent(new RequestsMatchedEvent(negotiateId, proposalId, volunteer.accountId(),
				sponsor.accountId()));
		return new SentRequest(requestId, direction, negotiateId);
	}

	private static void rejectExisting(NegotiateStatus status) {
		if (status == NegotiateStatus.CANCEL) {
			throw new BusinessException(HttpStatus.CONFLICT, "PAIR_CANCELLED",
					"Negotiate giữa Proposal và Sponsor này đã bị hủy nên không thể gửi yêu cầu mới.");
		}
		throw new BusinessException(HttpStatus.CONFLICT, "PAIR_ALREADY_MATCHED",
				"Proposal và Sponsor này đã được ghép đôi.");
	}

}

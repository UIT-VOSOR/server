package vosor.server.negotiate.application;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.negotiate.NegotiateOpening;
import vosor.server.negotiate.NegotiateParties;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.port.NegotiateRepository;

@Service
class NegotiateOpeningService implements NegotiateOpening {

	private final NegotiateRepository negotiates;

	NegotiateOpeningService(NegotiateRepository negotiates) {
		this.negotiates = negotiates;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<NegotiateStatus> findStatus(long proposalId, long sponsorPortfolioId) {
		return negotiates.findStatus(proposalId, sponsorPortfolioId);
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public long open(NegotiateParties parties) {
		return negotiates.create(parties);
	}

}

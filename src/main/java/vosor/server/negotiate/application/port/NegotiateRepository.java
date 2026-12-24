package vosor.server.negotiate.application.port;

import java.util.Optional;

import vosor.server.negotiate.NegotiateParties;
import vosor.server.negotiate.NegotiateStatus;

public interface NegotiateRepository {

	Optional<NegotiateStatus> findStatus(long proposalId, long sponsorPortfolioId);

	/** Tạo Negotiate và cuộc hội thoại loại {@code NEGOTIATE} với hai thành viên. */
	long create(NegotiateParties parties);

}

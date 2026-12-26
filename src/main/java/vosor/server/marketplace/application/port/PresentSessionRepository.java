package vosor.server.marketplace.application.port;

import java.util.Optional;

import vosor.server.common.Visibility;

public interface PresentSessionRepository {

	/** Proposal đang gắn với một phiên {@code PENDING} hoặc {@code LIVE}. */
	boolean existsActiveWithProposal(long proposalId);

	/** Package đang gắn với một phiên {@code PENDING} hoặc {@code LIVE}. */
	boolean existsActiveWithPackage(long packageId);

	/** Phiên đang {@code LIVE} và chưa bị xóa. */
	Optional<LiveSession> findLive(long presentSessionId);

	record LiveSession(long ownerAccountId, Visibility visibility) {
	}

}

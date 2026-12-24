package vosor.server.marketplace.application.port;

public interface PresentSessionRepository {

	/** Proposal đang gắn với một phiên {@code PENDING} hoặc {@code LIVE}. */
	boolean existsActiveWithProposal(long proposalId);

	/** Package đang gắn với một phiên {@code PENDING} hoặc {@code LIVE}. */
	boolean existsActiveWithPackage(long packageId);

}

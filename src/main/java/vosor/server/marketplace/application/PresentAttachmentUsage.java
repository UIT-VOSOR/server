package vosor.server.marketplace.application;

import org.springframework.stereotype.Component;

import vosor.server.marketplace.application.port.PresentSessionRepository;
import vosor.server.portfolio.AttachmentUsage;

/** Proposal/Package đang gắn với phiên Present chờ video hoặc đang diễn ra. */
@Component
class PresentAttachmentUsage implements AttachmentUsage {

	private final PresentSessionRepository sessions;

	PresentAttachmentUsage(PresentSessionRepository sessions) {
		this.sessions = sessions;
	}

	@Override
	public boolean isProposalInUse(long proposalId) {
		return sessions.existsActiveWithProposal(proposalId);
	}

	@Override
	public boolean isPackageInUse(long packageId) {
		return sessions.existsActiveWithPackage(packageId);
	}

}

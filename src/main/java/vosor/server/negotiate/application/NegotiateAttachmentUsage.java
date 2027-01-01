package vosor.server.negotiate.application;

import org.springframework.stereotype.Component;

import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.portfolio.AttachmentUsage;

/** Proposal/Package đang liên kết với Negotiate {@code PENDING}. */
@Component
class NegotiateAttachmentUsage implements AttachmentUsage {

	private final NegotiateRepository negotiates;

	NegotiateAttachmentUsage(NegotiateRepository negotiates) {
		this.negotiates = negotiates;
	}

	@Override
	public boolean isProposalInUse(long proposalId) {
		return negotiates.existsPendingWithProposal(proposalId);
	}

	@Override
	public boolean isPackageInUse(long packageId) {
		return negotiates.existsPendingWithPackage(packageId);
	}

}

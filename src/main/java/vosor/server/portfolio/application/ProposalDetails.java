package vosor.server.portfolio.application;

import vosor.server.portfolio.application.port.ProposalRepository.ProposalData;

/** Proposal cùng tài khoản sở hữu. */
public record ProposalDetails(long ownerAccountId, ProposalData data) {
}

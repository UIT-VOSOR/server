package vosor.server.negotiate;

/** Hai bên của một Negotiate: Volunteer sở hữu Proposal, và Sponsor. */
public record NegotiateParties(long proposalId, long volunteerPortfolioId, long volunteerAccountId,
		long sponsorPortfolioId, long sponsorAccountId) {
}

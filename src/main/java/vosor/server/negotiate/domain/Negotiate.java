package vosor.server.negotiate.domain;

import java.time.Instant;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

import vosor.server.common.UserRole;
import vosor.server.negotiate.CancelSource;
import vosor.server.negotiate.NegotiateStatus;

/**
 * Negotiate giữa một Proposal và một Sponsor (BR23).
 *
 * @param completionDeadline cũng là hạn Post-report (BR18)
 */
public record Negotiate(long id, long conversationId, long proposalId, long volunteerPortfolioId,
		long sponsorPortfolioId, NegotiateState state, @Nullable LocalDate completionDeadline, Instant createdAt,
		@Nullable Instant signedAt, @Nullable Instant cancelledAt, @Nullable CancelSource cancelSource,
		@Nullable Instant completedAt) {

	public boolean isPending() {
		return state.status() == NegotiateStatus.PENDING;
	}

	public boolean hasParty(UserRole role, long portfolioId) {
		return switch (role) {
			case VOLUNTEER -> volunteerPortfolioId == portfolioId;
			case SPONSOR -> sponsorPortfolioId == portfolioId;
			case ADMIN -> false;
		};
	}

}

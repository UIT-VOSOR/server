package vosor.server.negotiate;

import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/**
 * Thông tin Negotiate mà module khác được dùng.
 *
 * @param completionDeadline cũng là hạn Post-report (BR18)
 */
public record NegotiateInfo(long id, long proposalId, long volunteerAccountId, long sponsorAccountId,
		NegotiateStatus status, @Nullable LocalDate completionDeadline) {
}

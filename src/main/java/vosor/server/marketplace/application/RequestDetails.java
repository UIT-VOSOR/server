package vosor.server.marketplace.application;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.marketplace.RequestDirection;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;

/**
 * Yêu cầu để hiển thị.
 *
 * @param partner bên còn lại của yêu cầu
 * @param packages các Package kèm Interest để tham khảo
 */
public record RequestDetails(long id, RequestDirection direction, Organization partner, ProposalInfo proposal,
		List<PackageInfo> packages, @Nullable Long sourcePostId, @Nullable Long sourcePresentSessionId,
		Instant createdAt) {
}

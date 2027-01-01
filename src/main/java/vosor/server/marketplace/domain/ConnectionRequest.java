package vosor.server.marketplace.domain;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.marketplace.RequestDirection;

/**
 * Yêu cầu Apply hoặc Interest giữa một Proposal và một Sponsor.
 *
 * @param packageIds các Package kèm Interest để tham khảo (BR21); rỗng với Apply
 * @param negotiateId khác {@code null} khi đã ghép đôi, yêu cầu bị khóa
 */
public record ConnectionRequest(long id, RequestDirection direction, long proposalId, long sponsorPortfolioId,
		RequestSource source, List<Long> packageIds, @Nullable Long negotiateId, Instant createdAt) {

	public boolean isMatched() {
		return negotiateId != null;
	}

}

package vosor.server.marketplace.application.port;

import java.util.Optional;
import java.util.Set;

import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.marketplace.RequestDirection;
import vosor.server.marketplace.domain.ConnectionRequest;
import vosor.server.marketplace.domain.RequestSource;

/** Yêu cầu Apply/Interest ({@code connection_requests}, {@code request_packages}). */
public interface ConnectionRequestRepository {

	/**
	 * Xếp hàng mọi thao tác trên cùng cặp Proposal–Sponsor tới hết giao dịch. Nếu không, Apply và Interest gửi cùng lúc
	 * sẽ không thấy nhau và cặp không được ghép; ràng buộc UNIQUE không bắt được trường hợp này.
	 */
	void lockPair(long proposalId, long sponsorPortfolioId);

	Optional<ConnectionRequest> find(long requestId);

	boolean exists(long proposalId, long sponsorPortfolioId, RequestDirection direction);

	long create(long proposalId, long sponsorPortfolioId, RequestDirection direction, RequestSource source,
			Set<Long> packageIds);

	/** Xóa yêu cầu chưa ghép đôi của cặp theo một chiều, nếu có. */
	void deleteUnmatched(long proposalId, long sponsorPortfolioId, RequestDirection direction);

	/** @return {@code false} nếu yêu cầu đã ghép đôi hoặc không còn */
	boolean deleteUnmatched(long requestId);

	/** Gắn Negotiate cho cả hai yêu cầu của cặp, từ đó hai yêu cầu bị khóa. */
	void markMatched(long proposalId, long sponsorPortfolioId, long negotiateId);

	/** Yêu cầu chưa ghép đôi gắn với một trong các Proposal, mới nhất trước. */
	CursorPage<ConnectionRequest> findUnmatchedByProposals(RequestDirection direction, Set<Long> proposalIds,
			CursorPageRequest page);

	/** Yêu cầu chưa ghép đôi gắn với Sponsor, mới nhất trước. */
	CursorPage<ConnectionRequest> findUnmatchedBySponsor(RequestDirection direction, long sponsorPortfolioId,
			CursorPageRequest page);

}

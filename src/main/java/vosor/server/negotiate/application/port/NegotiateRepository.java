package vosor.server.negotiate.application.port;

import java.util.Optional;

import vosor.server.negotiate.NegotiateParties;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.ChatChannel.NegotiateSummary;

public interface NegotiateRepository {

	Optional<NegotiateStatus> findStatus(long proposalId, long sponsorPortfolioId);

	/** @return rỗng nếu là kênh Standard */
	Optional<NegotiateSummary> findByConversation(long conversationId);

	boolean existsPendingWithProposal(long proposalId);

	/** Package được chọn áp dụng cho một Negotiate đang {@code PENDING}. */
	boolean existsPendingWithPackage(long packageId);

	/** Tạo Negotiate và cuộc hội thoại loại {@code NEGOTIATE} với hai thành viên. */
	long create(NegotiateParties parties);

}

package vosor.server.negotiate;

import java.util.Optional;

/** Mở Negotiate khi ghép đôi Proposal–Sponsor (BR20, AD-04). */
public interface NegotiateOpening {

	/** Trạng thái Negotiate của cặp; rỗng nếu cặp chưa từng ghép đôi. Mỗi cặp có tối đa một Negotiate (BR23). */
	Optional<NegotiateStatus> findStatus(long proposalId, long sponsorPortfolioId);

	/**
	 * Tạo Negotiate {@code PENDING} cùng cuộc hội thoại của hai bên. Phải gọi trong giao dịch của bên gọi, để Negotiate
	 * và các yêu cầu được ghép cùng thành công hoặc cùng hủy.
	 *
	 * @return id của Negotiate
	 */
	long open(NegotiateParties parties);

}

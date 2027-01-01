package vosor.server.portfolio;

/** Hệ thống tự chuyển Proposal sang Closed (BR22). */
public interface ProposalClosing {

	/**
	 * Khóa Proposal tới hết giao dịch đổi trạng thái Negotiate. Gọi trước khi ghi Negotiate và kiểm tra điều kiện của
	 * {@link #closeProposal}, để không bỏ sót Negotiate khác của Proposal đang được ghép đôi, ký hoặc hủy cùng lúc.
	 */
	void lockProposal(long proposalId);

	/**
	 * Chuyển Proposal sang {@code CLOSED}; đã Closed thì không đổi gì. Phải gọi trong giao dịch đổi trạng thái
	 * Negotiate. Bên gọi tự kiểm tra điều kiện: Proposal có ít nhất một Negotiate đã ký ({@code SIGNED} hoặc
	 * {@code COMPLETE}) và không còn Negotiate nào {@code PENDING}.
	 */
	void closeProposal(long proposalId);

}

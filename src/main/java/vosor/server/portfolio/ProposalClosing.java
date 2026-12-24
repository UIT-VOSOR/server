package vosor.server.portfolio;

/** Hệ thống tự chuyển Proposal sang Closed (BR22). */
public interface ProposalClosing {

	/**
	 * Chuyển Proposal sang {@code CLOSED}; đã Closed thì không đổi gì. Phải gọi trong giao dịch đổi trạng thái
	 * Negotiate. Bên gọi tự kiểm tra điều kiện: Proposal có ít nhất một Negotiate {@code SIGNED} và không còn Negotiate
	 * nào {@code PENDING}.
	 */
	void closeProposal(long proposalId);

}

package vosor.server.portfolio.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.application.CustomField;
import vosor.server.portfolio.application.ProposalContent;

public interface ProposalRepository {

	Optional<ProposalData> find(long proposalId);

	/** Proposal của một Volunteer, mới nhất trước. */
	CursorPage<ProposalData> findByOwner(long volunteerPortfolioId, CursorPageRequest page);

	/** Khóa Proposal tới hết giao dịch rồi đọc. */
	Optional<ProposalData> lock(long proposalId);

	long create(long volunteerPortfolioId, ProposalContent content);

	/** Thay toàn bộ nội dung, trừ trạng thái. */
	void update(long proposalId, ProposalContent content);

	void updateStatus(long proposalId, OpenStatus status);

	/** @return {@code false} nếu có bản ghi đính kèm tham chiếu tới Proposal; khi đó giao dịch phải được hủy */
	boolean delete(long proposalId);

	record ProposalData(ProposalInfo info, List<CustomField> customFields, Instant createdAt, Instant updatedAt) {
	}

}

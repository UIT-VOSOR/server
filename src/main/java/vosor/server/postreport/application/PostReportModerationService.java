package vosor.server.postreport.application;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.AccountSanctions;
import vosor.server.account.WarningCause;
import vosor.server.account.WarningNotice;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.negotiate.NegotiateDirectory;
import vosor.server.postreport.PostReportModeration;
import vosor.server.postreport.application.port.PostReportRepository;

@Service
@Transactional(propagation = Propagation.MANDATORY)
class PostReportModerationService implements PostReportModeration {

	private static final WarningNotice ILLEGAL_CONTENT = new WarningNotice(
			"Nội dung đánh giá trong Post-report vi phạm quy định và đã bị xóa.", WarningNotice.MIN_DAYS);

	private static final WarningNotice ILLEGAL_IMAGE = new WarningNotice(
			"Hình ảnh minh chứng trong Post-report vi phạm quy định và đã bị xóa.", WarningNotice.MIN_DAYS);

	private final PostReportRepository postReports;

	private final NegotiateDirectory negotiates;

	private final AccountSanctions sanctions;

	PostReportModerationService(PostReportRepository postReports, NegotiateDirectory negotiates,
			AccountSanctions sanctions) {
		this.postReports = postReports;
		this.negotiates = negotiates;
		this.sanctions = sanctions;
	}

	@Override
	public void removeAnswer(long answerId, long adminId, long violationReportId) {
		RemovedPart removed = postReports.removeTextAnswer(answerId, adminId)
				.orElseThrow(() -> new ResourceNotFoundException("câu trả lời đánh giá", answerId));
		warnOnce(removed, ILLEGAL_CONTENT, adminId, violationReportId);
	}

	@Override
	public void removeEvidence(long evidenceId, long adminId, long violationReportId) {
		RemovedPart removed = postReports.removeEvidence(evidenceId, adminId)
				.orElseThrow(() -> new ResourceNotFoundException("ảnh minh chứng", evidenceId));
		warnOnce(removed, ILLEGAL_IMAGE, adminId, violationReportId);
	}

	/** Chỉ nội dung đầu tiên bị xóa của mỗi bên trong một Post-report dẫn tới cảnh cáo. */
	private void warnOnce(RemovedPart removed, WarningNotice notice, long adminId, long violationReportId) {
		long volunteerId = negotiates.find(Set.of(removed.negotiateId())).get(removed.negotiateId())
				.volunteerAccountId();
		long authorId = removed.reviewerAccountId() != null ? removed.reviewerAccountId() : volunteerId;
		if (postReports.countRemoved(removed.postReportId(), authorId, authorId == volunteerId) == 1) {
			sanctions.warn(authorId, adminId, notice, WarningCause.violationReport(violationReportId));
		}
	}

}

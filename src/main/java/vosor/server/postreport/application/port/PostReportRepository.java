package vosor.server.postreport.application.port;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.postreport.application.FormContent;
import vosor.server.postreport.application.NewEvidence;
import vosor.server.postreport.application.PostReport;
import vosor.server.postreport.application.RemovedPart;
import vosor.server.postreport.application.Review;

/** Thao tác soạn form, nộp đánh giá, nộp minh chứng cần khóa Negotiate trước. */
public interface PostReportRepository {

	/** @return id của Post-report vừa tạo; rỗng nếu Negotiate đã có Post-report */
	OptionalLong createIfAbsent(long negotiateId);

	Optional<PostReport> findByNegotiate(long negotiateId);

	/** Các Negotiate trong danh sách đã có Post-report. */
	Set<Long> findOpenedNegotiateIds(Collection<Long> negotiateIds);

	/** Post-report có ít nhất một nội dung đã nộp và chưa bị xóa; mới mở trước. */
	CursorPage<PostReport> findWithContent(Collection<Long> negotiateIds, CursorPageRequest page);

	/** @return id của form */
	long createForm(long postReportId, long creatorAccountId, FormContent content);

	/** Thay tiêu đề và toàn bộ câu hỏi của bản nháp; câu hỏi nhận id mới. */
	void replaceForm(long formId, FormContent content);

	void publishForm(long formId);

	/** @return id của đánh giá */
	long createReview(long postReportId, long formId, long reviewerAccountId);

	void addAnswers(long reviewId, List<Review.Answer> answers);

	/** Thêm ảnh và ghi thời điểm nộp. */
	void addEvidences(long postReportId, List<NewEvidence> evidences);

	/** Khóa Post-report tới hết giao dịch. Rỗng nếu không có câu trả lời văn bản nào chưa xóa với id này. */
	Optional<RemovedPart> removeTextAnswer(long answerId, long adminId);

	/** Khóa Post-report tới hết giao dịch. Rỗng nếu không có ảnh nào chưa xóa với id này. */
	Optional<RemovedPart> removeEvidence(long evidenceId, long adminId);

	/** Số nội dung đã bị xóa của một bên trong Post-report. */
	int countRemoved(long postReportId, long reviewerAccountId, boolean includeEvidences);

}

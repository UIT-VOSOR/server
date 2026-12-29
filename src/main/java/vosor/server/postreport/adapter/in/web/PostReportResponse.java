package vosor.server.postreport.adapter.in.web;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.NegotiateStatus;
import vosor.server.postreport.application.PartStatus;
import vosor.server.postreport.application.PostReportDetails;
import vosor.server.postreport.application.QuestionType;
import vosor.server.postreport.application.Review;
import vosor.server.postreport.application.ReviewForm;

record PostReportResponse(
		long negotiateId,
		@Schema(description = "COMPLETE khi Post-report đã đủ ba phần") NegotiateStatus negotiateStatus,
		@Schema(description = "Hạn hoàn tất, cũng là hạn Post-report") @Nullable LocalDate completionDeadline,
		Instant openedAt,
		@Schema(description = "Form về tổ chức đang đăng nhập, kể cả bản nháp; null nếu chưa soạn") @Nullable FormInfo myForm,
		@Schema(description = "false khi form đã được công bố") boolean myFormEditable,
		@Schema(description = "Form của đối tác để điền; null nếu đối tác chưa công bố") @Nullable FormInfo partnerForm,
		@Schema(description = "Đánh giá của tổ chức đang đăng nhập về đối tác") ReviewPart myReview,
		@Schema(description = "Đánh giá của đối tác về tổ chức đang đăng nhập") ReviewPart partnerReview,
		@Schema(description = "Minh chứng trả quyền lợi do Volunteer nộp") EvidencePart evidence) {

	static PostReportResponse of(PostReportDetails details) {
		return new PostReportResponse(details.negotiateId(), details.negotiateStatus(), details.completionDeadline(),
				details.openedAt(), FormInfo.of(details.myForm()), details.myFormEditable(),
				FormInfo.of(details.partnerForm()), ReviewPart.of(details.myReviewStatus(), details.myReview()),
				ReviewPart.of(details.partnerReviewStatus(), details.partnerReview()),
				new EvidencePart(details.evidenceStatus(), details.evidenceSubmittedAt(),
						details.evidences().stream().map(EvidenceImageResponse::of).toList()));
	}

	record FormInfo(String title,
			@Schema(description = "null nếu là bản nháp, đối tác chưa thấy") @Nullable Instant publishedAt,
			List<QuestionInfo> questions) {

		static @Nullable FormInfo of(@Nullable ReviewForm form) {
			return form == null ? null : new FormInfo(form.title(), form.publishedAt(), form.questions().stream()
					.map(question -> new QuestionInfo(question.id(), question.type(), question.content())).toList());
		}

	}

	record QuestionInfo(long id, QuestionType type, String content) {
	}

	record ReviewPart(PartStatus status, @Nullable Instant submittedAt,
			@Schema(description = "Không gồm câu trả lời bị Quản trị viên xóa do vi phạm; không phải trả lời lại") List<AnswerInfo> answers) {

		static ReviewPart of(PartStatus status, @Nullable Review review) {
			return review == null ? new ReviewPart(status, null, List.of())
					: new ReviewPart(status, review.submittedAt(), review.answers().stream()
							.map(answer -> new AnswerInfo(answer.questionId(), answer.star(), answer.text())).toList());
		}

	}

	record AnswerInfo(long questionId, @Nullable Integer star, @Nullable String text) {
	}

	record EvidencePart(PartStatus status, @Nullable Instant submittedAt,
			@Schema(description = "Không gồm ảnh bị Quản trị viên xóa do vi phạm; không phải nộp lại") List<EvidenceImageResponse> images) {
	}

}

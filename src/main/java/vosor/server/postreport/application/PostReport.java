package vosor.server.postreport.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/** Post-report của một Negotiate: đánh giá của hai bên và minh chứng trả quyền lợi (BR25). */
public record PostReport(long id, long negotiateId, Instant openedAt, @Nullable Instant evidenceSubmittedAt,
		List<ReviewForm> forms, List<Review> reviews, List<Evidence> evidences) {

	public Optional<ReviewForm> formBy(long creatorAccountId) {
		return forms.stream().filter(form -> form.creatorAccountId() == creatorAccountId).findFirst();
	}

	public Optional<Review> reviewBy(long reviewerAccountId) {
		return reviews.stream().filter(review -> review.reviewerAccountId() == reviewerAccountId).findFirst();
	}

	/** Form đối tác xem và điền được; bản nháp coi như chưa có. */
	public Optional<ReviewForm> publishedFormBy(long creatorAccountId) {
		return formBy(creatorAccountId).filter(ReviewForm::isPublished);
	}

	public PartStatus reviewStatus(long reviewerAccountId) {
		return reviewBy(reviewerAccountId).isPresent() ? PartStatus.SUBMITTED : PartStatus.NOT_SUBMITTED;
	}

	/** Tính theo lần nộp: ảnh bị xóa do vi phạm, kể cả mọi ảnh, thì vẫn là đã nộp (D-26). */
	public PartStatus evidenceStatus() {
		return evidenceSubmittedAt != null ? PartStatus.SUBMITTED : PartStatus.NOT_SUBMITTED;
	}

	/** Đủ ba phần (UC33-BR6). */
	public boolean isComplete(long volunteerAccountId, long sponsorAccountId) {
		return reviewStatus(volunteerAccountId) == PartStatus.SUBMITTED
				&& reviewStatus(sponsorAccountId) == PartStatus.SUBMITTED
				&& evidenceStatus() == PartStatus.SUBMITTED;
	}

}

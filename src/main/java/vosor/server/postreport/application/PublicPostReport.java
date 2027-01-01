package vosor.server.postreport.application;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;

/**
 * Kết quả Post-report công khai trên portfolio của hai bên (BR12), chỉ gồm phần đã nộp và chưa bị xóa.
 *
 * @param volunteerReview đánh giá của Volunteer về Sponsor
 * @param sponsorReview đánh giá của Sponsor về Volunteer
 */
public record PublicPostReport(long id, long proposalId, String proposalName, Organization volunteer,
		Organization sponsor, Instant openedAt, @Nullable PublicReview volunteerReview,
		@Nullable PublicReview sponsorReview, List<PostReportDetails.Image> evidences) {

	public record PublicReview(String formTitle, Instant submittedAt, List<PublicAnswer> answers) {
	}

	public record PublicAnswer(QuestionType type, String question, @Nullable Integer star, @Nullable String text) {
	}

}

package vosor.server.postreport.adapter.in.web;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.postreport.application.PublicPostReport;
import vosor.server.postreport.application.PublicPostReport.PublicReview;
import vosor.server.postreport.application.QuestionType;

record PublicPostReportResponse(
		long id,
		PublicProposalInfo proposal,
		PublicPartyInfo volunteer,
		PublicPartyInfo sponsor,
		Instant openedAt,
		@Schema(description = "Đánh giá của Volunteer về Sponsor; null nếu chưa nộp")
		@Nullable PublicReviewInfo volunteerReview,
		@Schema(description = "Đánh giá của Sponsor về Volunteer; null nếu chưa nộp")
		@Nullable PublicReviewInfo sponsorReview,
		@Schema(description = "Minh chứng trả quyền lợi của Volunteer") List<EvidenceImageResponse> evidences) {

	static PublicPostReportResponse of(PublicPostReport report) {
		return new PublicPostReportResponse(report.id(),
				new PublicProposalInfo(report.proposalId(), report.proposalName()),
				PublicPartyInfo.of(report.volunteer()), PublicPartyInfo.of(report.sponsor()), report.openedAt(),
				PublicReviewInfo.of(report.volunteerReview()), PublicReviewInfo.of(report.sponsorReview()),
				report.evidences().stream().map(EvidenceImageResponse::of).toList());
	}

	record PublicProposalInfo(long id, String name) {
	}

	record PublicPartyInfo(long accountId, String name,
			@Schema(description = "URL tạm thời của logo, hạn 5 phút; không lưu lại") @Nullable URI logoUrl,
			@Schema(description = "Có tick xanh Verified") boolean verified) {

		static PublicPartyInfo of(Organization organization) {
			return new PublicPartyInfo(organization.accountId(), organization.name(), organization.logoUrl(),
					organization.verified());
		}

		/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
		@Override
		public String toString() {
			return "PublicPartyInfo[accountId=%d]".formatted(accountId);
		}

	}

	record PublicReviewInfo(String formTitle, Instant submittedAt, List<PublicAnswerInfo> answers) {

		static @Nullable PublicReviewInfo of(@Nullable PublicReview review) {
			return review == null ? null : new PublicReviewInfo(review.formTitle(), review.submittedAt(),
					review.answers().stream().map(answer -> new PublicAnswerInfo(answer.type(), answer.question(),
							answer.star(), answer.text())).toList());
		}

	}

	record PublicAnswerInfo(QuestionType type, String question, @Nullable Integer star, @Nullable String text) {
	}

}

package vosor.server.postreport.application;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.NegotiateStatus;

/**
 * Post-report theo góc nhìn của một bên.
 */
public record PostReportDetails(long negotiateId, NegotiateStatus negotiateStatus,
		@Nullable LocalDate completionDeadline, Instant openedAt, @Nullable ReviewForm myForm, boolean myFormEditable,
		@Nullable ReviewForm partnerForm, PartStatus myReviewStatus, @Nullable Review myReview,
		PartStatus partnerReviewStatus, @Nullable Review partnerReview,
		PartStatus evidenceStatus, @Nullable Instant evidenceSubmittedAt,
		List<Image> evidences) {

	/** @param url URL có chữ ký, hạn 5 phút */
	public record Image(long id, URI url, @Nullable String caption) {

		/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
		@Override
		public String toString() {
			return "Image[id=%d]".formatted(id);
		}

	}

}

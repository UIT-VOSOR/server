package vosor.server.postreport.application;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.negotiate.NegotiateCompletion;
import vosor.server.negotiate.NegotiateDirectory;
import vosor.server.negotiate.NegotiateInfo;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.postreport.application.port.PostReportRepository;

/** Chỉ hai bên của Negotiate dùng được Post-report; người khác nhận 404. */
@Component
class PostReportAccess {

	private final NegotiateDirectory negotiates;

	private final NegotiateCompletion completion;

	private final PostReportRepository postReports;

	PostReportAccess(NegotiateDirectory negotiates, NegotiateCompletion completion,
			PostReportRepository postReports) {
		this.negotiates = negotiates;
		this.completion = completion;
		this.postReports = postReports;
	}

	/** Xem được cả khi Negotiate đã {@code COMPLETE}. */
	Opened require(AuthenticatedUser user, long negotiateId) {
		Map<Long, NegotiateInfo> found = negotiates.find(Set.of(negotiateId));
		return opened(requireParty(user, negotiateId, Optional.ofNullable(found.get(negotiateId))));
	}

	/** Yêu cầu Negotiate đang {@code SIGNED}, không khóa; chỉ để từ chối sớm trước khi gọi kho file. */
	Opened requireSigned(AuthenticatedUser user, long negotiateId) {
		Opened opened = require(user, negotiateId);
		requireSigned(opened.negotiate());
		return opened;
	}

	/** Khóa Negotiate tới hết giao dịch và yêu cầu đang {@code SIGNED} (UC33-BR1). */
	Opened lockSigned(AuthenticatedUser user, long negotiateId) {
		NegotiateInfo negotiate = requireParty(user, negotiateId, completion.lock(negotiateId));
		requireSigned(negotiate);
		return opened(negotiate);
	}

	private static NegotiateInfo requireParty(AuthenticatedUser user, long negotiateId,
			Optional<NegotiateInfo> negotiate) {
		return negotiate
				.filter(found -> user.isOwner(found.volunteerAccountId()) || user.isOwner(found.sponsorAccountId()))
				.orElseThrow(() -> new ResourceNotFoundException("Negotiate", negotiateId));
	}

	private static void requireSigned(NegotiateInfo negotiate) {
		if (negotiate.status() != NegotiateStatus.SIGNED) {
			throw new BusinessException(HttpStatus.CONFLICT, "NEGOTIATE_NOT_SIGNED",
					"Chỉ thực hiện được khi Negotiate đang Signed.");
		}
	}

	private Opened opened(NegotiateInfo negotiate) {
		return new Opened(negotiate, postReports.findByNegotiate(negotiate.id())
				.orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "POST_REPORT_NOT_OPEN",
						"Post-report chỉ mở khi checklist đã được tick đủ.")));
	}

	record Opened(NegotiateInfo negotiate, PostReport postReport) {

		long partnerOf(AuthenticatedUser user) {
			return user.isOwner(negotiate.volunteerAccountId()) ? negotiate.sponsorAccountId()
					: negotiate.volunteerAccountId();
		}

	}

}

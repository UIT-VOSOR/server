package vosor.server.postreport.application;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.negotiate.NegotiateDirectory;
import vosor.server.negotiate.NegotiateInfo;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.postreport.PostReportOpenedEvent;
import vosor.server.postreport.application.port.PostReportRepository;

/** Mở Post-report khi checklist nhận đủ (UC41-BR4, UC30-BR6). Gọi lại nhiều lần vẫn chỉ mở và thông báo một lần. */
@Service
public class PostReportOpeningService {

	private final PostReportRepository postReports;

	private final NegotiateDirectory negotiates;

	private final TransactionTemplate transactions;

	private final ApplicationEventPublisher events;

	PostReportOpeningService(PostReportRepository postReports, NegotiateDirectory negotiates,
			TransactionTemplate transactions, ApplicationEventPublisher events) {
		this.postReports = postReports;
		this.negotiates = negotiates;
		this.transactions = transactions;
		this.events = events;
	}

	public void open(long negotiateId) {
		transactions.executeWithoutResult(status -> {
			NegotiateInfo negotiate = negotiates.find(Set.of(negotiateId)).get(negotiateId);
			// Negotiate có thể đã kết thúc trước khi sự kiện được xử lý
			if (negotiate.status() != NegotiateStatus.SIGNED) {
				return;
			}
			OptionalLong created = postReports.createIfAbsent(negotiateId);
			if (created.isPresent()) {
				events.publishEvent(new PostReportOpenedEvent(created.getAsLong(), negotiateId,
						negotiate.proposalId(), negotiate.volunteerAccountId(), negotiate.sponsorAccountId()));
			}
		});
	}

	/** Mở bù cho Negotiate đã nhận đủ checklist mà chưa có Post-report (quyết định D-24). */
	public void openMissing() {
		List<Long> missing = new ArrayList<>(negotiates.findIdsWithCompletedChecklist());
		missing.removeAll(postReports.findOpenedNegotiateIds(missing));
		missing.forEach(this::open);
	}

}

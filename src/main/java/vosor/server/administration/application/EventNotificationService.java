package vosor.server.administration.application;

import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.AccountBlockedEvent;
import vosor.server.account.AccountUnblockedEvent;
import vosor.server.account.AccountWarnedEvent;
import vosor.server.account.OrganizationDirectory;
import vosor.server.account.VerificationReviewedEvent;
import vosor.server.account.VerificationStatus;
import vosor.server.account.WarningReason;
import vosor.server.account.WarningRemovedEvent;
import vosor.server.administration.NotificationCreatedEvent;
import vosor.server.administration.ReportHandledEvent;
import vosor.server.administration.ReportStatus;
import vosor.server.administration.application.port.NotificationRepository;
import vosor.server.administration.application.port.ReportRepository;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.marketplace.RequestDirection;
import vosor.server.marketplace.RequestSentEvent;
import vosor.server.marketplace.RequestsMatchedEvent;
import vosor.server.negotiate.ConversationUnreadEvent;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateDecisionChangedEvent;
import vosor.server.negotiate.NegotiateDirectory;
import vosor.server.negotiate.NegotiateInfo;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.NegotiateStatusChangedEvent;
import vosor.server.negotiate.NegotiateUpdatedEvent;
import vosor.server.negotiate.PaymentReceivedEvent;
import vosor.server.portfolio.ProposalPackageCatalog;
import vosor.server.postreport.PostReportOpenedEvent;
import vosor.server.postreport.ReviewFormPublishedEvent;

/**
 * Tạo thông báo từ sự kiện của các module. Tiêu đề theo SRS; nội dung chỉ có khi cần nêu lý do (quyết định D-18). Gọi
 * lại với cùng sự kiện không tạo thêm thông báo (D-16).
 */
@Service
@Transactional
public class EventNotificationService {

	/** Độ dài cột {@code notifications.title}, tính theo ký tự Unicode. */
	static final int MAX_TITLE_LENGTH = 255;

	private final NotificationRepository notifications;

	private final OrganizationDirectory organizations;

	private final ProposalPackageCatalog catalog;

	private final NegotiateDirectory negotiates;

	private final ReportRepository reports;

	private final ApplicationEventPublisher events;

	EventNotificationService(NotificationRepository notifications, OrganizationDirectory organizations,
			ProposalPackageCatalog catalog, NegotiateDirectory negotiates, ReportRepository reports,
			ApplicationEventPublisher events) {
		this.notifications = notifications;
		this.organizations = organizations;
		this.catalog = catalog;
		this.negotiates = negotiates;
		this.reports = reports;
		this.events = events;
	}

	/** UC19-BR4, UC21-BR4. */
	public void requestSent(RequestSentEvent event) {
		String template = event.direction() == RequestDirection.APPLY ? "Bạn có yêu cầu Apply mới từ %s"
				: "Bạn có yêu cầu Interest mới từ %s";
		long senderId = event.senderAccountId();
		String sender = organizations.findByAccountIds(Set.of(senderId)).get(senderId).name();
		create(event.recipientAccountId(), "request-sent:" + event.requestId(), NotificationType.NEW_REQUEST,
				title(template, sender), null,
				new NotificationRef(NotificationRef.Type.CONNECTION_REQUEST, event.requestId()));
	}

	/** UC19-BR5. */
	public void requestsMatched(RequestsMatchedEvent event) {
		String title = title("Ghép đôi thành công: Negotiate cho %s đã được mở", proposalName(event.proposalId()));
		for (long accountId : new long[] { event.volunteerAccountId(), event.sponsorAccountId() }) {
			create(accountId, "requests-matched:" + event.negotiateId(), NotificationType.NEGOTIATE_MATCHED, title,
					null, new NotificationRef(NotificationRef.Type.NEGOTIATE, event.negotiateId()));
		}
	}

	/** UC23-BR6, quyết định D-21. Chat trong Negotiate dẫn tới màn hình Negotiate. */
	public void conversationUnread(ConversationUnreadEvent event) {
		long senderId = event.senderAccountId();
		String sender = organizations.findByAccountIds(Set.of(senderId)).get(senderId).name();
		Long negotiateId = event.negotiateId();
		create(event.recipientAccountId(), "conversation-unread:" + event.messageId(), NotificationType.NEW_MESSAGE,
				title("Tin nhắn mới từ %s", sender), null,
				negotiateId != null ? new NotificationRef(NotificationRef.Type.NEGOTIATE, negotiateId)
						: new NotificationRef(NotificationRef.Type.CONVERSATION, event.conversationId()));
	}

	/** UC42-BR2, UC55-BR2. */
	public void negotiateDecisionChanged(NegotiateDecisionChangedEvent event) {
		String action = switch (event.current()) {
			case CANCEL -> "chọn Hủy";
			case SIGN -> "chọn Ký";
			case NONE -> event.previous() == NegotiateDecision.SIGN ? "bỏ chọn Ký" : "bỏ chọn Hủy";
		};
		create(event.partnerAccountId(), "negotiate-decision-changed:" + event.changeId(),
				NotificationType.PARTNER_DECISION,
				title("Đối tác đã " + action + " trong Negotiate %s", proposalName(event.proposalId())), null,
				new NotificationRef(NotificationRef.Type.NEGOTIATE, event.negotiateId()));
	}

	/** UC45-BR3, UC50-BR2, UC54-BR4, UC56-BR4. */
	public void negotiateUpdated(NegotiateUpdatedEvent event) {
		String template = switch (event.change()) {
			case COMPLETION_DEADLINE -> "Sponsor đã đặt hạn hoàn tất cho Negotiate %s";
			case CONTRACT -> "Hợp đồng bản mềm của Negotiate %s đã được cập nhật";
			case PAYMENT_RECIPIENT -> "Volunteer đã cập nhật thông tin nhận tiền cho Negotiate %s";
			case CHECKLIST -> "Checklist tài trợ của Negotiate %s đã được cập nhật";
		};
		create(event.partnerAccountId(), "negotiate-updated:" + event.changeId(), NotificationType.NEGOTIATE_UPDATE,
				title(template, proposalName(event.proposalId())), null,
				new NotificationRef(NotificationRef.Type.NEGOTIATE, event.negotiateId()));
	}

	/** UC30-BR5: báo cho cả hai bên. */
	public void paymentReceived(PaymentReceivedEvent event) {
		String title = title(event.duplicate() ? "Một khoản hiện kim của Negotiate %s đã bị thanh toán hai lần"
				: "Một khoản hiện kim của Negotiate %s đã được thanh toán", proposalName(event.proposalId()));
		for (long accountId : new long[] { event.volunteerAccountId(), event.sponsorAccountId() }) {
			create(accountId, "payment-received:" + event.paymentOrderId(), NotificationType.NEGOTIATE_UPDATE, title,
					null, new NotificationRef(NotificationRef.Type.NEGOTIATE, event.negotiateId()));
		}
	}

	/**
	 * UC33-BR6: Complete thì báo cho cả hai bên. Ký, Hủy đã có thông báo về lựa chọn của đối tác; Complete do Quản trị
	 * viên hoặc do một bên bị chặn dùng chung tiêu đề này.
	 */
	public void negotiateStatusChanged(NegotiateStatusChangedEvent event) {
		if (event.current() != NegotiateStatus.COMPLETE) {
			return;
		}
		NegotiateInfo negotiate = negotiates.find(Set.of(event.negotiateId())).get(event.negotiateId());
		notifyParties(negotiate.volunteerAccountId(), negotiate.sponsorAccountId(),
				"negotiate-completed:" + event.negotiateId(), NotificationType.NEGOTIATE_UPDATE,
				title("Negotiate %s đã Complete", proposalName(event.proposalId())), event.negotiateId());
	}

	/** UC41-BR5. */
	public void postReportOpened(PostReportOpenedEvent event) {
		notifyParties(event.volunteerAccountId(), event.sponsorAccountId(),
				"post-report-opened:" + event.postReportId(), NotificationType.POST_REPORT_OPENED,
				title("Post-report của Negotiate %s đã mở", proposalName(event.proposalId())), event.negotiateId());
	}

	/** Quyết định D-26. */
	public void reviewFormPublished(ReviewFormPublishedEvent event) {
		create(event.partnerAccountId(), "review-form-published:" + event.reviewFormId(),
				NotificationType.NEGOTIATE_UPDATE,
				title("Đối tác đã công bố form đánh giá trong Negotiate %s", proposalName(event.proposalId())), null,
				new NotificationRef(NotificationRef.Type.NEGOTIATE, event.negotiateId()));
	}

	private void notifyParties(long volunteerAccountId, long sponsorAccountId, String eventKey, NotificationType type,
			String title, long negotiateId) {
		for (long accountId : new long[] { volunteerAccountId, sponsorAccountId }) {
			create(accountId, eventKey, type, title, null,
					new NotificationRef(NotificationRef.Type.NEGOTIATE, negotiateId));
		}
	}

	/** UC39-BR4. */
	public void verificationReviewed(VerificationReviewedEvent event) {
		create(event.accountId(), "verification-reviewed:" + event.requestId(), NotificationType.VERIFICATION_RESULT,
				event.status() == VerificationStatus.ACCEPTED ? "Yêu cầu xác minh của bạn đã được chấp nhận"
						: "Yêu cầu xác minh của bạn đã được từ chối",
				event.denyReason(),
				new NotificationRef(NotificationRef.Type.VERIFICATION_REQUEST, event.requestId()));
	}

	/** UC37-BR8, UC38-BR4, UC63-BR5. */
	public void accountWarned(AccountWarnedEvent event) {
		Long referenceId = event.referenceId();
		NotificationRef ref = event.reason() == WarningReason.POST_DELETED && referenceId != null
				? new NotificationRef(NotificationRef.Type.POST, referenceId) : portfolio(event.accountId());
		String title = switch (event.reason()) {
			case POST_DELETED -> "Bài đăng của bạn đã bị xóa do vi phạm và tài khoản bị cảnh cáo";
			case VERIFICATION_REVOKED -> "Tick xanh Verified của bạn đã bị thu hồi và tài khoản bị cảnh cáo";
			// PRESENT_VIOLATION có tiêu đề riêng theo UC38-BR8, bổ sung cùng phiên Present ở Phase 3 (#94)
			case MANUAL, VIOLATION_REPORT, PRESENT_VIOLATION -> "Tài khoản của bạn đã bị cảnh cáo";
		};
		create(event.accountId(), "account-warned:" + event.warningId(),
				event.reason() == WarningReason.VERIFICATION_REVOKED ? NotificationType.VERIFICATION_REVOKED
						: NotificationType.WARNING,
				title, event.message(), ref);
	}

	/** UC37-BR8. */
	public void warningRemoved(WarningRemovedEvent event) {
		create(event.accountId(), "warning-removed:" + event.warningId(), NotificationType.WARNING,
				"Tài khoản của bạn đã bị gỡ cảnh cáo", null, portfolio(event.accountId()));
	}

	/** UC37-BR8. */
	public void accountBlocked(AccountBlockedEvent event) {
		create(event.accountId(), "account-blocked:" + event.blockId(), NotificationType.BLOCK,
				"Tài khoản của bạn đã bị chặn", event.reason(), portfolio(event.accountId()));
	}

	/** UC37-BR8. */
	public void accountUnblocked(AccountUnblockedEvent event) {
		create(event.accountId(), "account-unblocked:" + event.blockId(), NotificationType.BLOCK,
				"Tài khoản của bạn đã bị bỏ chặn", null, portfolio(event.accountId()));
	}

	/** UC44-BR11. Không đưa ghi chú nội bộ của Quản trị viên vào thông báo. */
	public void reportHandled(ReportHandledEvent event) {
		ReportData report = reports.find(event.reportId())
				.orElseThrow(() -> new ResourceNotFoundException("báo cáo vi phạm", event.reportId()));
		NotificationRef ref = new NotificationRef(switch (report.targetType()) {
			case PORTFOLIO -> NotificationRef.Type.ACCOUNT;
			case POST -> NotificationRef.Type.POST;
		}, report.targetId());
		create(event.reporterAccountId(), "report-handled:" + event.reportId(), NotificationType.REPORT_RESULT,
				"Báo cáo của bạn đã được xử lý",
				event.status() == ReportStatus.RESOLVED ? "Quản trị viên đã áp dụng biện pháp xử lý."
						: "Quản trị viên đã xem xét và bỏ qua báo cáo.",
				ref);
	}

	private String proposalName(long proposalId) {
		return catalog.findProposals(Set.of(proposalId)).get(proposalId).name();
	}

	private void create(long accountId, String eventKey, NotificationType type, String title,
			@Nullable String content, NotificationRef ref) {
		notifications.createIfAbsent(new NewNotification(accountId, eventKey, type, title, content, ref))
				.ifPresent(id -> events.publishEvent(new NotificationCreatedEvent(id, accountId)));
	}

	private static NotificationRef portfolio(long accountId) {
		return new NotificationRef(NotificationRef.Type.ACCOUNT, accountId);
	}

	/** Tên dài tối đa 255 ký tự, nên rút gọn tên để cả tiêu đề vừa cột. */
	static String title(String template, String name) {
		int available = MAX_TITLE_LENGTH - template.formatted("").length();
		if (name.codePointCount(0, name.length()) <= available) {
			return template.formatted(name);
		}
		return template.formatted(name.substring(0, name.offsetByCodePoints(0, available - 1)) + "…");
	}

}

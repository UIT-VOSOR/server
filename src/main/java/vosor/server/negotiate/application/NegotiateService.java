package vosor.server.negotiate.application;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.UserRole;
import vosor.server.negotiate.CancelSource;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateDecisionChangedEvent;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.NegotiateStatusChangedEvent;
import vosor.server.negotiate.NegotiateUpdatedEvent;
import vosor.server.negotiate.application.port.ContractDraftRepository;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.negotiate.domain.Negotiate;
import vosor.server.negotiate.domain.NegotiateState;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalClosing;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;

/** Lịch sử tài trợ (UC31), chọn Hủy (UC42) và hạn hoàn tất (UC50). */
@Service
@Transactional
public class NegotiateService {

	private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final int MAX_YEAR = 9999;

	private final NegotiateRepository negotiates;

	private final ContractDraftRepository contracts;

	private final NegotiateAccess access;

	private final ProposalPackageCatalog catalog;

	private final ProposalClosing proposalClosing;

	private final ApplicationEventPublisher events;

	NegotiateService(NegotiateRepository negotiates, ContractDraftRepository contracts, NegotiateAccess access,
			ProposalPackageCatalog catalog, ProposalClosing proposalClosing, ApplicationEventPublisher events) {
		this.negotiates = negotiates;
		this.contracts = contracts;
		this.access = access;
		this.catalog = catalog;
		this.proposalClosing = proposalClosing;
		this.events = events;
	}

	/** @param status {@code null} là mọi trạng thái */
	@Transactional(readOnly = true)
	public CursorPage<NegotiateDetails> list(AuthenticatedUser user, @Nullable NegotiateStatus status,
			CursorPageRequest page) {
		CursorPage<Negotiate> found = negotiates.findByParty(user.role(), access.portfolioId(user), status, page);
		return new CursorPage<>(details(user.role(), found.content()), found.nextCursor());
	}

	@Transactional(readOnly = true)
	public NegotiateDetails get(AuthenticatedUser user, long negotiateId) {
		return details(user.role(), List.of(access.require(user, negotiateId))).getFirst();
	}

	/** UC42: chọn Hủy hoặc bỏ chọn; hai bên cùng chọn Hủy thì Negotiate chuyển {@code CANCEL}. */
	public NegotiateDetails chooseCancel(AuthenticatedUser user, long negotiateId, boolean selected) {
		Negotiate negotiate = access.lockPending(user, negotiateId);
		NegotiateDecision previous = negotiate.state().decisionOf(user.role());
		// Bỏ chọn Hủy khi đang chọn Ký thì không đổi gì
		if (selected != (previous == NegotiateDecision.CANCEL)) {
			NegotiateDecision decision = selected ? NegotiateDecision.CANCEL : NegotiateDecision.NONE;
			NegotiateState state = negotiate.state().decide(user.role(), decision);
			if (state.status() != NegotiateStatus.PENDING) {
				// Khóa trước mọi lệnh ghi: sửa negotiates hai lần trong một giao dịch làm PostgreSQL kiểm tra lại khóa
				// ngoại và giữ khóa chia sẻ trên Proposal, hai giao dịch như vậy cùng nâng khóa sẽ deadlock
				proposalClosing.lockProposal(negotiate.proposalId());
			}
			negotiates.updateDecisions(negotiateId, state.volunteerDecision(), state.sponsorDecision());
			events.publishEvent(new NegotiateDecisionChangedEvent(UUID.randomUUID(), negotiateId,
					negotiate.proposalId(), access.partnerAccountId(user, negotiate), previous, decision));
			if (state.status() == NegotiateStatus.CANCEL) {
				cancel(negotiate, CancelSource.BOTH_PARTIES);
			}
		}
		return get(user, negotiateId);
	}

	/** UC50: Sponsor đặt hạn hoàn tất, cũng là hạn Post-report (BR18). */
	public NegotiateDetails setCompletionDeadline(AuthenticatedUser user, long negotiateId, LocalDate deadline) {
		Negotiate negotiate = access.lockPending(user, negotiateId);
		if (!deadline.isAfter(LocalDate.now(ZONE)) || deadline.getYear() > MAX_YEAR) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_COMPLETION_DEADLINE",
					"Hạn hoàn tất phải sau ngày hiện tại.");
		}
		if (!deadline.equals(negotiate.completionDeadline())) {
			negotiates.updateCompletionDeadline(negotiateId, deadline);
			events.publishEvent(new NegotiateUpdatedEvent(UUID.randomUUID(), negotiateId, negotiate.proposalId(),
					access.partnerAccountId(user, negotiate), NegotiateUpdatedEvent.Change.COMPLETION_DEADLINE));
		}
		return get(user, negotiateId);
	}

	private void cancel(Negotiate negotiate, CancelSource source) {
		negotiates.markCancelled(negotiate.id(), source);
		events.publishEvent(new NegotiateStatusChangedEvent(negotiate.id(), negotiate.proposalId(),
				negotiate.state().status(), NegotiateStatus.CANCEL));
		closeProposalIfSettled(negotiate.proposalId());
	}

	/**
	 * BR22. Phải khóa Proposal trước: hai Negotiate cuối cùng rời {@code PENDING} cùng lúc, hoặc một ghép đôi mới đang
	 * chạy, đều phải thấy kết quả của nhau.
	 */
	private void closeProposalIfSettled(long proposalId) {
		if (negotiates.isProposalSettled(proposalId)) {
			proposalClosing.closeProposal(proposalId);
		}
	}

	private List<NegotiateDetails> details(UserRole role, List<Negotiate> rows) {
		List<Long> ids = rows.stream().map(Negotiate::id).toList();
		Map<Long, Organization> partners = access.partners(role, rows);
		Map<Long, ProposalInfo> proposals = catalog
				.findProposals(rows.stream().map(Negotiate::proposalId).collect(Collectors.toSet()));
		Map<Long, List<Long>> packageIds = negotiates.findPackageIds(ids);
		Map<Long, PackageInfo> packages = catalog
				.findPackages(packageIds.values().stream().flatMap(List::stream).collect(Collectors.toSet()));
		Map<Long, List<ChecklistItem>> checklists = negotiates.findChecklistItems(ids).stream()
				.collect(Collectors.groupingBy(ChecklistItem::negotiateId));
		Map<Long, ContractDraft> drafts = contracts.findByNegotiates(ids).stream()
				.collect(Collectors.toMap(ContractDraft::negotiateId, Function.identity()));
		UserRole partnerRole = role == UserRole.VOLUNTEER ? UserRole.SPONSOR : UserRole.VOLUNTEER;
		return rows.stream().map(row -> new NegotiateDetails(row.id(), row.conversationId(),
				partners.get(NegotiateAccess.partnerPortfolioId(role, row)), proposals.get(row.proposalId()),
				row.state().status(), row.state().decisionOf(role), row.state().decisionOf(partnerRole),
				row.completionDeadline(), drafts.get(row.id()),
				packageIds.getOrDefault(row.id(), List.of()).stream().map(packages::get).toList(),
				checklists.getOrDefault(row.id(), List.of()), row.createdAt(), row.signedAt(), row.cancelledAt(),
				row.cancelSource(), row.completedAt())).toList();
	}

}

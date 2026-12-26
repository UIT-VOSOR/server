package vosor.server.portfolio.application;

import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.UserRole;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.ProposalClosing;
import vosor.server.portfolio.ProposalUpdatedEvent;
import vosor.server.portfolio.application.port.ProposalRepository;
import vosor.server.portfolio.application.port.ProposalRepository.ProposalData;

/**
 * Tạo, sửa, xóa Proposal (UC10–UC12), đổi Open/Closed (UC52) và danh sách Proposal ở portfolio công khai (UC06).
 *
 * <p>Mọi thao tác ghi cần người gọi là Volunteer, controller đã kiểm tra vai trò.
 */
@Service
public class ProposalService implements ProposalClosing {

	private final ProposalRepository proposals;

	private final AttachmentRules rules;

	private final OrganizationDirectory organizations;

	private final ApplicationEventPublisher events;

	ProposalService(ProposalRepository proposals, AttachmentRules rules, OrganizationDirectory organizations,
			ApplicationEventPublisher events) {
		this.proposals = proposals;
		this.rules = rules;
		this.organizations = organizations;
		this.events = events;
	}

	/** Gồm cả Proposal đã Closed; tổ chức không phải Volunteer thì danh sách rỗng. */
	@Transactional(readOnly = true)
	public CursorPage<ProposalDetails> list(long accountId, CursorPageRequest page) {
		Organization owner = organizations.findPublic(accountId)
				.orElseThrow(() -> new ResourceNotFoundException("tổ chức", accountId));
		if (owner.role() != UserRole.VOLUNTEER) {
			return new CursorPage<>(List.of(), null);
		}
		return proposals.findByOwner(owner.portfolioId(), page).map(data -> new ProposalDetails(accountId, data));
	}

	@Transactional(readOnly = true)
	public ProposalDetails get(long proposalId) {
		ProposalData data = proposals.find(proposalId).orElseThrow(() -> notFound(proposalId));
		long portfolioId = data.info().volunteerPortfolioId();
		return new ProposalDetails(
				organizations.findByVolunteerPortfolioIds(Set.of(portfolioId)).get(portfolioId).accountId(), data);
	}

	@Transactional
	public ProposalDetails create(AuthenticatedUser user, ProposalContent content) {
		rules.requireFields(content.fieldIds());
		return get(proposals.create(portfolioId(user), content));
	}

	@Transactional
	public ProposalDetails update(AuthenticatedUser user, long proposalId, ProposalContent content) {
		lockOwn(user, proposalId);
		rules.requireFields(content.fieldIds());
		proposals.update(proposalId, content);
		events.publishEvent(new ProposalUpdatedEvent(proposalId));
		return get(proposalId);
	}

	@Transactional
	public ProposalDetails changeStatus(AuthenticatedUser user, long proposalId, OpenStatus status) {
		if (lockOwn(user, proposalId).info().status() != status) {
			if (status == OpenStatus.CLOSED) {
				rules.requireProposalClosable(proposalId);
			}
			proposals.updateStatus(proposalId, status);
		}
		return get(proposalId);
	}

	/** Chỉ xóa được Proposal chưa từng được đính kèm (BR31). */
	@Transactional
	public void delete(AuthenticatedUser user, long proposalId) {
		lockOwn(user, proposalId);
		if (!proposals.delete(proposalId)) {
			throw AttachmentRules.alreadyAttached();
		}
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void lockProposal(long proposalId) {
		proposals.lock(proposalId).orElseThrow(() -> notFound(proposalId));
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void closeProposal(long proposalId) {
		ProposalData proposal = proposals.lock(proposalId).orElseThrow(() -> notFound(proposalId));
		if (proposal.info().isOpen()) {
			proposals.updateStatus(proposalId, OpenStatus.CLOSED);
		}
	}

	private ProposalData lockOwn(AuthenticatedUser user, long proposalId) {
		ProposalData proposal = proposals.lock(proposalId).orElseThrow(() -> notFound(proposalId));
		if (proposal.info().volunteerPortfolioId() != portfolioId(user)) {
			throw new AccessDeniedException("Không sở hữu Proposal");
		}
		return proposal;
	}

	private long portfolioId(AuthenticatedUser user) {
		return organizations.findByAccountIds(Set.of(user.id())).get(user.id()).portfolioId();
	}

	private static ResourceNotFoundException notFound(long proposalId) {
		return new ResourceNotFoundException("Proposal", proposalId);
	}

}

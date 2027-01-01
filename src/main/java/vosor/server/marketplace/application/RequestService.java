package vosor.server.marketplace.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.UserRole;
import vosor.server.common.Viewer;
import vosor.server.marketplace.RequestDirection;
import vosor.server.marketplace.application.port.ConnectionRequestRepository;
import vosor.server.marketplace.application.port.PostRepository;
import vosor.server.marketplace.domain.ConnectionRequest;
import vosor.server.marketplace.domain.Post;
import vosor.server.marketplace.domain.RequestSource;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;

/**
 * Gửi Apply (UC19), Interest (UC21), xem và xóa yêu cầu (UC60).
 *
 * <p>Đáp lại một yêu cầu đã nhận thì không kiểm tra lại bài nguồn: bài có thể đã bị xóa, ẩn hoặc có phần đính kèm đã
 * Closed (quyết định 25/12/2026, #35, #36). Không gửi được yêu cầu tới tổ chức đang bị chặn.
 */
@Service
@Transactional
public class RequestService {

	private final ConnectionRequestRepository requests;

	private final PostRepository posts;

	private final MatchingService matching;

	private final AttachmentPolicy attachments;

	private final OrganizationDirectory organizations;

	private final ProposalPackageCatalog catalog;

	RequestService(ConnectionRequestRepository requests, PostRepository posts, MatchingService matching,
			AttachmentPolicy attachments, OrganizationDirectory organizations, ProposalPackageCatalog catalog) {
		this.requests = requests;
		this.posts = posts;
		this.matching = matching;
		this.attachments = attachments;
		this.organizations = organizations;
		this.catalog = catalog;
	}

	/** Gửi Apply qua bài đăng của Sponsor. */
	public SentRequest applyToPost(AuthenticatedUser user, long postId, long proposalId) {
		Post post = requireAcceptingPost(user, postId, UserRole.SPONSOR);
		Organization volunteer = organization(user.id());
		attachments.requireOwnOpenProposal(volunteer, proposalId);
		return matching.send(RequestDirection.APPLY, proposalId, volunteer, organization(post.authorAccountId()),
				RequestSource.post(postId), Set.of());
	}

	/** Gửi Interest tới Proposal đính kèm trong bài đăng của Volunteer. */
	public SentRequest showInterestInPost(AuthenticatedUser user, long postId, Set<Long> packageIds) {
		Post post = requireAcceptingPost(user, postId, UserRole.VOLUNTEER);
		Organization sponsor = organization(user.id());
		attachments.requireOwnOpenPackages(sponsor, packageIds);
		return matching.send(RequestDirection.INTEREST, post.proposalId(), organization(post.authorAccountId()),
				sponsor, RequestSource.post(postId), packageIds);
	}

	/** Đáp lại Interest bằng Apply của chính Proposal mà Interest nhắm tới (quyết định 25/12/2026, #35). */
	public SentRequest replyWithApply(AuthenticatedUser user, long requestId) {
		Organization volunteer = organization(user.id());
		ConnectionRequest received = requireReceived(volunteer, requestId);
		Organization sponsor = sponsorOf(received);
		requireNotBlocked(sponsor);
		attachments.requireOwnOpenProposal(volunteer, received.proposalId());
		return matching.send(RequestDirection.APPLY, received.proposalId(), volunteer, sponsor, received.source(),
				Set.of());
	}

	/** Đáp lại Apply bằng Interest tới Proposal của Apply đó. */
	public SentRequest replyWithInterest(AuthenticatedUser user, long requestId, Set<Long> packageIds) {
		Organization sponsor = organization(user.id());
		ConnectionRequest received = requireReceived(sponsor, requestId);
		ProposalInfo proposal = proposalOf(received);
		Organization volunteer = volunteerOf(proposal);
		requireNotBlocked(volunteer);
		if (!proposal.isOpen()) {
			throw AttachmentPolicy.notOpen();
		}
		attachments.requireOwnOpenPackages(sponsor, packageIds);
		return matching.send(RequestDirection.INTEREST, proposal.id(), volunteer, sponsor, received.source(),
				packageIds);
	}

	/** Bên gửi xóa yêu cầu của mình khi chưa ghép đôi. */
	public void delete(AuthenticatedUser user, long requestId) {
		Organization me = organization(user.id());
		ConnectionRequest request = requests.find(requestId).filter(found -> isParty(me, found))
				.orElseThrow(() -> notFound(requestId));
		if (request.direction() != sentBy(me.role())) {
			throw new AccessDeniedException("Không phải bên gửi yêu cầu");
		}
		requests.lockPair(request.proposalId(), request.sponsorPortfolioId());
		if (!requests.deleteUnmatched(requestId) && requests.find(requestId).isPresent()) {
			throw new BusinessException(HttpStatus.CONFLICT, "REQUEST_MATCHED",
					"Yêu cầu đã được ghép đôi nên không thể xóa.");
		}
	}

	/** Yêu cầu đã gửi, chưa ghép đôi. */
	@Transactional(readOnly = true)
	public CursorPage<RequestDetails> listSent(AuthenticatedUser user, CursorPageRequest page) {
		return list(organization(user.id()), sentBy(user.role()), page);
	}

	/** Yêu cầu nhận được, chưa ghép đôi. */
	@Transactional(readOnly = true)
	public CursorPage<RequestDetails> listReceived(AuthenticatedUser user, CursorPageRequest page) {
		return list(organization(user.id()), sentBy(user.role()).opposite(), page);
	}

	private CursorPage<RequestDetails> list(Organization me, RequestDirection direction, CursorPageRequest page) {
		boolean volunteer = me.role() == UserRole.VOLUNTEER;
		CursorPage<ConnectionRequest> found = volunteer
				? requests.findUnmatchedByProposals(direction, catalog.findProposalIds(me.portfolioId()), page)
				: requests.findUnmatchedBySponsor(direction, me.portfolioId(), page);

		List<ConnectionRequest> rows = found.content();
		Map<Long, ProposalInfo> proposals = catalog
				.findProposals(rows.stream().map(ConnectionRequest::proposalId).distinct().toList());
		Map<Long, PackageInfo> packages = catalog.findPackages(
				rows.stream().map(ConnectionRequest::packageIds).flatMap(Collection::stream).distinct().toList());
		Map<Long, Organization> partners = volunteer
				? organizations.findBySponsorPortfolioIds(
						rows.stream().map(ConnectionRequest::sponsorPortfolioId).distinct().toList())
				: organizations.findByVolunteerPortfolioIds(
						proposals.values().stream().map(ProposalInfo::volunteerPortfolioId).distinct().toList());
		return found.map(row -> {
			ProposalInfo proposal = proposals.get(row.proposalId());
			long partnerId = volunteer ? row.sponsorPortfolioId() : proposal.volunteerPortfolioId();
			return new RequestDetails(row.id(), row.direction(), partners.get(partnerId), proposal,
					row.packageIds().stream().map(packages::get).toList(), row.source().postId(),
					row.source().presentSessionId(), row.createdAt());
		});
	}

	/** Bài mà người dùng xem được, thuộc loại tổ chức nhận được yêu cầu này, và mọi phần đính kèm còn Open. */
	private Post requireAcceptingPost(AuthenticatedUser user, long postId, UserRole authorRole) {
		Post post = posts.find(postId)
				.filter(found -> Viewer.of(user).canView(found.visibility(), found.authorAccountId()))
				.orElseThrow(() -> postNotFound(postId));
		Organization author = organization(post.authorAccountId());
		if (author.isBlocked()) {
			throw postNotFound(postId);
		}
		if (author.role() != authorRole) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST_TARGET",
					"Apply chỉ gửi tới bài đăng của Sponsor, Interest chỉ gửi tới bài đăng của Volunteer.");
		}
		if (!attachments.allOpen(post.proposalId(), post.packageIds())) {
			throw new BusinessException(HttpStatus.CONFLICT, "POST_NOT_ACCEPTING_REQUESTS",
					"Bài đăng có phần đính kèm đã Closed nên không nhận yêu cầu.");
		}
		return post;
	}

	private ConnectionRequest requireReceived(Organization me, long requestId) {
		return requests.find(requestId)
				.filter(found -> isParty(me, found) && found.direction() == sentBy(me.role()).opposite())
				.orElseThrow(() -> notFound(requestId));
	}

	private boolean isParty(Organization me, ConnectionRequest request) {
		return me.role() == UserRole.VOLUNTEER
				? proposalOf(request).volunteerPortfolioId() == me.portfolioId()
				: request.sponsorPortfolioId() == me.portfolioId();
	}

	private ProposalInfo proposalOf(ConnectionRequest request) {
		return catalog.findProposals(Set.of(request.proposalId())).get(request.proposalId());
	}

	private Organization volunteerOf(ProposalInfo proposal) {
		long portfolioId = proposal.volunteerPortfolioId();
		return organizations.findByVolunteerPortfolioIds(Set.of(portfolioId)).get(portfolioId);
	}

	private Organization sponsorOf(ConnectionRequest request) {
		long portfolioId = request.sponsorPortfolioId();
		return organizations.findBySponsorPortfolioIds(Set.of(portfolioId)).get(portfolioId);
	}

	private Organization organization(long accountId) {
		return organizations.findByAccountIds(Set.of(accountId)).get(accountId);
	}

	private static RequestDirection sentBy(UserRole role) {
		return role == UserRole.VOLUNTEER ? RequestDirection.APPLY : RequestDirection.INTEREST;
	}

	private static void requireNotBlocked(Organization partner) {
		if (partner.isBlocked()) {
			throw new BusinessException(HttpStatus.CONFLICT, "PARTNER_BLOCKED",
					"Tổ chức này đang bị chặn nên không nhận yêu cầu.");
		}
	}

	private static ResourceNotFoundException postNotFound(long postId) {
		return new ResourceNotFoundException("bài đăng", postId);
	}

	private static ResourceNotFoundException notFound(long requestId) {
		return new ResourceNotFoundException("yêu cầu", requestId);
	}

}

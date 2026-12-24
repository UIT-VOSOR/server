package vosor.server.marketplace.application;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import vosor.server.account.Organization;
import vosor.server.common.BusinessException;
import vosor.server.common.UserRole;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;

/** Quy tắc đính kèm (BR21): Proposal/Package của chính tổ chức và đang Open. */
@Component
class AttachmentPolicy {

	private final ProposalPackageCatalog catalog;

	AttachmentPolicy(ProposalPackageCatalog catalog) {
		this.catalog = catalog;
	}

	/** Bài của Volunteer kèm đúng một Proposal, bài của Sponsor kèm ít nhất một Package. */
	void requireAttachments(Organization author, PostContent content, @Nullable Long currentProposalId,
			Set<Long> currentPackageIds) {
		Long proposalId = content.proposalId();
		if (author.role() == UserRole.VOLUNTEER) {
			if (proposalId == null || !content.packageIds().isEmpty()) {
				throw invalid("Bài đăng của Volunteer phải đính kèm đúng một Proposal.");
			}
			requireOwnProposal(author, proposalId, proposalId.equals(currentProposalId));
		}
		else {
			if (proposalId != null || content.packageIds().isEmpty()) {
				throw invalid("Bài đăng của Sponsor phải đính kèm ít nhất một Package.");
			}
			requireOwnPackages(author, content.packageIds(), currentPackageIds);
		}
	}

	void requireOwnOpenProposal(Organization volunteer, long proposalId) {
		requireOwnProposal(volunteer, proposalId, false);
	}

	void requireOwnOpenPackages(Organization sponsor, Set<Long> packageIds) {
		requireOwnPackages(sponsor, packageIds, Set.of());
	}

	/** Bài có phần đính kèm đã Closed thì không nhận yêu cầu mới. */
	boolean allOpen(@Nullable Long proposalId, List<Long> packageIds) {
		return (proposalId == null || catalog.findProposals(Set.of(proposalId)).get(proposalId).isOpen())
				&& catalog.findPackages(packageIds).values().stream().allMatch(PackageInfo::isOpen);
	}

	private void requireOwnProposal(Organization volunteer, long proposalId, boolean alreadyAttached) {
		ProposalInfo proposal = catalog.findProposals(Set.of(proposalId)).get(proposalId);
		if (proposal == null || proposal.volunteerPortfolioId() != volunteer.portfolioId()) {
			throw notFound();
		}
		if (!alreadyAttached && !proposal.isOpen()) {
			throw notOpen();
		}
	}

	private void requireOwnPackages(Organization sponsor, Set<Long> packageIds, Set<Long> alreadyAttached) {
		Map<Long, PackageInfo> packages = catalog.findPackages(packageIds);
		if (packages.size() != packageIds.size() || packages.values().stream()
				.anyMatch(item -> item.sponsorPortfolioId() != sponsor.portfolioId())) {
			throw notFound();
		}
		if (packages.values().stream().anyMatch(item -> !item.isOpen() && !alreadyAttached.contains(item.id()))) {
			throw notOpen();
		}
	}

	private static BusinessException invalid(String message) {
		return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_ATTACHMENT", message);
	}

	/** Không phân biệt "không tồn tại" với "của tổ chức khác", để không lộ Proposal/Package của họ. */
	private static BusinessException notFound() {
		return new BusinessException(HttpStatus.BAD_REQUEST, "ATTACHMENT_NOT_FOUND",
				"Không tìm thấy Proposal/Package trong portfolio của bạn.");
	}

	/** MSG 31. */
	static BusinessException notOpen() {
		return new BusinessException(HttpStatus.CONFLICT, "ATTACHMENT_NOT_OPEN",
				"Phần đính kèm phải ở trạng thái Open.");
	}

}

package vosor.server.marketplace.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.marketplace.application.port.PostRepository;
import vosor.server.marketplace.application.port.PostSearch;
import vosor.server.marketplace.application.port.PostSearch.Document;
import vosor.server.marketplace.domain.Post;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;

/** Giữ dữ liệu tìm kiếm khớp với bài đăng và phần đính kèm. */
@Service
public class PostSearchIndexer {

	private final PostRepository posts;

	private final PostSearch search;

	private final ProposalPackageCatalog catalog;

	PostSearchIndexer(PostRepository posts, PostSearch search, ProposalPackageCatalog catalog) {
		this.posts = posts;
		this.search = search;
		this.catalog = catalog;
	}

	@Transactional
	public void refreshByProposal(long proposalId) {
		refresh(posts.findIdsByProposal(proposalId));
	}

	@Transactional
	public void refreshByPackage(long packageId) {
		refresh(posts.findIdsByPackage(packageId));
	}

	/** Khóa bài trước khi đọc phần đính kèm, để không ghi đè bằng dữ liệu cũ hơn. */
	private void refresh(List<Long> postIds) {
		postIds.forEach(id -> posts.lock(id).ifPresent(this::index));
	}

	void index(Post post) {
		Long proposalId = post.proposalId();
		Collection<ProposalInfo> proposals = catalog
				.findProposals(proposalId != null ? Set.of(proposalId) : Set.of()).values();
		Collection<PackageInfo> packages = catalog.findPackages(post.packageIds()).values();

		List<String> text = new ArrayList<>(List.of(post.caption()));
		Set<Long> fieldIds = new HashSet<>();
		for (ProposalInfo proposal : proposals) {
			Stream.of(proposal.name(), proposal.description()).filter(Objects::nonNull).forEach(text::add);
			fieldIds.addAll(proposal.fieldIds());
		}
		for (PackageInfo item : packages) {
			Stream.of(item.name(), item.description()).filter(Objects::nonNull).forEach(text::add);
			fieldIds.addAll(item.fieldIds());
		}
		List<BigDecimal> cashAmounts = packages.stream().filter(item -> item.type() == PackageType.CASH)
				.map(PackageInfo::cashAmount).filter(Objects::nonNull).toList();

		ProposalInfo proposal = proposals.stream().findFirst().orElse(null);
		search.index(post.id(), new Document(String.join("\n", text), fieldIds,
				proposal != null ? proposal.participantCount() : null,
				proposal != null ? proposal.scaleLevel() : null,
				proposal != null ? proposal.requiredBudget() : null,
				packages.stream().map(PackageInfo::type).collect(Collectors.toSet()), cashAmounts));
	}

}

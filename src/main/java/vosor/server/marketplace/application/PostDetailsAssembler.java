package vosor.server.marketplace.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.marketplace.domain.Post;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;

/** Ghép dữ liệu của module khác vào bài đăng; đọc theo lô để số truy vấn không tăng theo số bài. */
@Component
class PostDetailsAssembler {

	private final OrganizationDirectory organizations;

	private final ProposalPackageCatalog catalog;

	PostDetailsAssembler(OrganizationDirectory organizations, ProposalPackageCatalog catalog) {
		this.organizations = organizations;
		this.catalog = catalog;
	}

	List<PostDetails> assemble(List<Post> posts) {
		Map<Long, Organization> authors = organizations
				.findByAccountIds(posts.stream().map(Post::authorAccountId).distinct().toList());
		Map<Long, ProposalInfo> proposals = catalog
				.findProposals(posts.stream().map(Post::proposalId).filter(Objects::nonNull).distinct().toList());
		Map<Long, PackageInfo> packages = catalog
				.findPackages(posts.stream().map(Post::packageIds).flatMap(Collection::stream).distinct().toList());
		return posts.stream()
				.map(post -> new PostDetails(post.id(), authors.get(post.authorAccountId()), post.caption(),
						post.visibility(), post.proposalId() != null ? proposals.get(post.proposalId()) : null,
						post.packageIds().stream().map(packages::get).toList(), post.createdAt(), post.updatedAt()))
				.toList();
	}

}

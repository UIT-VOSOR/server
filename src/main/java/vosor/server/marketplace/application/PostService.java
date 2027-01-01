package vosor.server.marketplace.application;

import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.Viewer;
import vosor.server.marketplace.PostDeletedEvent;
import vosor.server.marketplace.PostPublishedEvent;
import vosor.server.marketplace.PostUpdatedEvent;
import vosor.server.marketplace.application.port.PostRepository;
import vosor.server.marketplace.application.port.PostSearch;
import vosor.server.marketplace.domain.Post;

/**
 * Xem, tìm (UC07, UC08), tạo, sửa, xóa bài đăng (UC51, UC57, UC58).
 *
 * <p>Bài của tổ chức đang bị chặn được ẩn với mọi người (quyết định 25/12/2026, #34), và hiện lại khi hết bị chặn.
 */
@Service
public class PostService {

	private final PostRepository posts;

	private final PostSearch search;

	private final PostSearchIndexer indexer;

	private final PostDetailsAssembler assembler;

	private final AttachmentPolicy attachments;

	private final OrganizationDirectory organizations;

	private final ApplicationEventPublisher events;

	PostService(PostRepository posts, PostSearch search, PostSearchIndexer indexer, PostDetailsAssembler assembler,
			AttachmentPolicy attachments, OrganizationDirectory organizations, ApplicationEventPublisher events) {
		this.posts = posts;
		this.search = search;
		this.indexer = indexer;
		this.assembler = assembler;
		this.attachments = attachments;
		this.organizations = organizations;
		this.events = events;
	}

	@Transactional(readOnly = true)
	public CursorPage<PostDetails> search(Viewer viewer, PostCriteria criteria, CursorPageRequest page) {
		CursorPage<Post> found = search.search(viewer, criteria, organizations.findBlockedAccountIds(), page);
		return new CursorPage<>(assembler.assemble(found.content()), found.nextCursor());
	}

	@Transactional(readOnly = true)
	public PostDetails get(Viewer viewer, long postId) {
		PostDetails details = details(posts.find(postId).orElseThrow(() -> notFound(postId)));
		if (details.author().isBlocked() || !viewer.canView(details.visibility(), details.author().accountId())) {
			throw notFound(postId);
		}
		return details;
	}

	@Transactional
	public PostDetails publish(AuthenticatedUser user, PostContent content) {
		attachments.requireAttachments(organization(user), content, null, Set.of());
		long postId = posts.create(user.id(), content.caption(), content.visibility(), content.proposalId(),
				content.packageIds());
		events.publishEvent(new PostPublishedEvent(postId, user.id()));
		return indexAndRead(postId);
	}

	/** Phần đính kèm giữ nguyên thì không cần còn Open; phần thêm mới phải Open. */
	@Transactional
	public PostDetails update(AuthenticatedUser user, long postId, PostContent content) {
		Post post = lockOwn(user, postId);
		attachments.requireAttachments(organization(user), content, post.proposalId(), Set.copyOf(post.packageIds()));
		posts.update(postId, content.caption(), content.visibility(), content.proposalId(), content.packageIds());
		events.publishEvent(new PostUpdatedEvent(postId, user.id()));
		return indexAndRead(postId);
	}

	@Transactional
	public void delete(AuthenticatedUser user, long postId) {
		lockOwn(user, postId);
		posts.delete(postId);
		events.publishEvent(new PostDeletedEvent(postId, user.id()));
	}

	private Post lockOwn(AuthenticatedUser user, long postId) {
		Post post = posts.lock(postId)
				.filter(found -> Viewer.of(user).canView(found.visibility(), found.authorAccountId()))
				.orElseThrow(() -> notFound(postId));
		user.requireOwner(post.authorAccountId());
		return post;
	}

	private PostDetails indexAndRead(long postId) {
		Post post = posts.find(postId).orElseThrow();
		indexer.index(post);
		return details(post);
	}

	private PostDetails details(Post post) {
		return assembler.assemble(List.of(post)).getFirst();
	}

	private Organization organization(AuthenticatedUser user) {
		return organizations.findByAccountIds(Set.of(user.id())).get(user.id());
	}

	private static ResourceNotFoundException notFound(long postId) {
		return new ResourceNotFoundException("bài đăng", postId);
	}

}

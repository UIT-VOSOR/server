package vosor.server.marketplace.application;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.AccountSanctions;
import vosor.server.account.WarningCause;
import vosor.server.account.WarningNotice;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.Viewer;
import vosor.server.marketplace.MarketplaceStatistics;
import vosor.server.marketplace.ModeratedPost;
import vosor.server.marketplace.PostDeletedEvent;
import vosor.server.marketplace.PostModeration;
import vosor.server.marketplace.application.port.PostModerationRepository;
import vosor.server.marketplace.application.port.PostRepository;
import vosor.server.marketplace.domain.Post;

/** Quản trị viên rà soát, xóa bài đăng vi phạm (UC38 – phần bài đăng) và số liệu Marketplace (UC40). */
@Service
@Transactional(readOnly = true)
public class PostModerationService implements PostModeration, MarketplaceStatistics {

	private final PostRepository posts;

	private final PostModerationRepository moderation;

	private final PostService viewing;

	private final PostDetailsAssembler assembler;

	private final AccountSanctions sanctions;

	private final ApplicationEventPublisher events;

	PostModerationService(PostRepository posts, PostModerationRepository moderation, PostService viewing,
			PostDetailsAssembler assembler, AccountSanctions sanctions, ApplicationEventPublisher events) {
		this.posts = posts;
		this.moderation = moderation;
		this.viewing = viewing;
		this.assembler = assembler;
		this.sanctions = sanctions;
		this.events = events;
	}

	public Page<PostDetails> search(ManagedPostCriteria criteria, Pageable pageable) {
		Page<Post> found = moderation.search(criteria, pageable);
		return new PageImpl<>(assembler.assemble(found.getContent()), pageable, found.getTotalElements());
	}

	/** Khác với Marketplace: gồm cả bài Chỉ mình tôi và bài của tổ chức đang bị chặn. */
	public PostDetails get(long postId) {
		Post post = posts.find(postId).orElseThrow(() -> notFound(postId));
		return assembler.assemble(List.of(post)).getFirst();
	}

	@Override
	public long requireVisible(Viewer viewer, long postId) {
		return viewing.get(viewer, postId).author().accountId();
	}

	@Override
	public Map<Long, ModeratedPost> findIncludingDeleted(Collection<Long> postIds) {
		return moderation.findIncludingDeleted(postIds).stream()
				.collect(Collectors.toMap(ModeratedPost::id, Function.identity()));
	}

	/** Các yêu cầu đã gửi qua bài giữ nguyên nguồn. */
	@Override
	@Transactional
	public void deleteViolating(long postId, long adminId, WarningNotice notice) {
		Post post = posts.lock(postId).orElseThrow(() -> notFound(postId));
		moderation.deleteByAdmin(postId, adminId);
		sanctions.warn(post.authorAccountId(), adminId, notice, WarningCause.postDeleted(postId));
		events.publishEvent(new PostDeletedEvent(postId, post.authorAccountId()));
	}

	@Override
	public MarketplaceFigures summarize(Instant from, Instant to) {
		return moderation.summarize(from, to);
	}

	private static ResourceNotFoundException notFound(long postId) {
		return new ResourceNotFoundException("bài đăng", postId);
	}

}

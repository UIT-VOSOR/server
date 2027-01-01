package vosor.server.marketplace.application.port;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import vosor.server.marketplace.MarketplaceStatistics.MarketplaceFigures;
import vosor.server.marketplace.ModeratedPost;
import vosor.server.marketplace.application.ManagedPostCriteria;
import vosor.server.marketplace.domain.Post;

/** Truy vấn bài đăng phục vụ quản trị. */
public interface PostModerationRepository {

	/** Mọi bài chưa xóa, bất kể quyền xem và trạng thái của chủ bài (UC38-BR1). */
	Page<Post> search(ManagedPostCriteria criteria, Pageable pageable);

	List<ModeratedPost> findIncludingDeleted(Collection<Long> postIds);

	/** Xóa mềm và ghi nhận Quản trị viên thực hiện (UC38-BR3). */
	void deleteByAdmin(long postId, long adminId);

	MarketplaceFigures summarize(Instant from, Instant to);

}

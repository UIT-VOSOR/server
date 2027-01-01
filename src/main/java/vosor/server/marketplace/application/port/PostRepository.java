package vosor.server.marketplace.application.port;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.common.Visibility;
import vosor.server.marketplace.domain.Post;

/** Bài đăng ({@code posts}, {@code post_packages}). Bài đã xóa được coi là không tồn tại. */
public interface PostRepository {

	Optional<Post> find(long postId);

	/** Đọc và khóa bài tới hết giao dịch, để lần sửa và lần cập nhật dữ liệu tìm kiếm đồng thời không ghi đè nhau. */
	Optional<Post> lock(long postId);

	long create(long authorAccountId, String caption, Visibility visibility, @Nullable Long proposalId,
			Set<Long> packageIds);

	/** Thay caption, quyền xem và phần đính kèm. */
	void update(long postId, String caption, Visibility visibility, @Nullable Long proposalId, Set<Long> packageIds);

	/** Xóa mềm, các yêu cầu đã gửi qua bài giữ nguồn. */
	void delete(long postId);

	/** Id các bài đính kèm Proposal, theo thứ tự tăng dần. */
	List<Long> findIdsByProposal(long proposalId);

	/** Id các bài đính kèm Package, theo thứ tự tăng dần. */
	List<Long> findIdsByPackage(long packageId);

}

package vosor.server.marketplace;

import java.util.Collection;
import java.util.Map;

import vosor.server.account.WarningNotice;
import vosor.server.common.Viewer;

/** Kiểm duyệt bài đăng, cho module quản trị xử lý báo cáo vi phạm (UC43, UC44). */
public interface PostModeration {

	/**
	 * Id tài khoản chủ bài, nếu người xem thấy được bài.
	 *
	 * @throws vosor.server.common.ResourceNotFoundException nếu bài không tồn tại, đã xóa hoặc không xem được (BR05)
	 */
	long requireVisible(Viewer viewer, long postId);

	/** @return bài theo id, gồm cả bài đã xóa; id không tồn tại thì không có trong kết quả */
	Map<Long, ModeratedPost> findIncludingDeleted(Collection<Long> postIds);

	/**
	 * Xóa bài vi phạm và cảnh cáo chủ bài trong giao dịch hiện tại (BR01).
	 *
	 * @throws vosor.server.common.ResourceNotFoundException nếu bài không tồn tại hoặc đã xóa
	 */
	void deleteViolating(long postId, long adminId, WarningNotice notice);

}

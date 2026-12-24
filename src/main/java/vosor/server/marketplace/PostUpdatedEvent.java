package vosor.server.marketplace;

/** Chủ bài vừa sửa caption, quyền xem hoặc phần đính kèm (UC57). */
public record PostUpdatedEvent(long postId, long authorAccountId) {
}

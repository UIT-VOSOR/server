package vosor.server.marketplace;

/** Chủ bài vừa xóa bài (UC58). */
public record PostDeletedEvent(long postId, long authorAccountId) {
}

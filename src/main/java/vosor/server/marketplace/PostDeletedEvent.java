package vosor.server.marketplace;

/** Bài vừa bị xóa, bởi chủ bài (UC58) hoặc Quản trị viên (UC38, UC44). */
public record PostDeletedEvent(long postId, long authorAccountId) {
}

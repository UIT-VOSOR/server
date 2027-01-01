package vosor.server.marketplace;

/** Bài đăng dưới góc nhìn của Quản trị viên, có thể đã bị xóa. */
public record ModeratedPost(long id, long authorAccountId, String caption, boolean deleted) {
}

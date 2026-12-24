package vosor.server.marketplace;

/** Tổ chức vừa đăng bài (UC51). */
public record PostPublishedEvent(long postId, long authorAccountId) {
}

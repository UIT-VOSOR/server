package vosor.server.marketplace.domain;

import org.jspecify.annotations.Nullable;

/** Nơi yêu cầu được gửi: đúng một trong bài đăng hoặc phiên Present. */
public record RequestSource(@Nullable Long postId, @Nullable Long presentSessionId) {

	public RequestSource {
		if ((postId == null) == (presentSessionId == null)) {
			throw new IllegalArgumentException("Yêu cầu phải có đúng một nguồn");
		}
	}

	public static RequestSource post(long postId) {
		return new RequestSource(postId, null);
	}

}

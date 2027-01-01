package vosor.server.common;

/** Giới hạn tần suất. {@link RateLimit#LOGIN} và {@link RateLimit#GUEST_API} đã được áp sẵn ở chuỗi filter bảo mật. */
public interface RateLimiter {

	/**
	 * Tính một lần gọi của {@code key}.
	 *
	 * @throws RateLimitExceededException nếu đã hết lượt; lần bị từ chối không bị tính
	 */
	void acquire(RateLimit limit, String key);

}

package vosor.server.common.events;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.modulith.events.EventPublication;

/**
 * Thử lại sự kiện mà listener xử lý lỗi ({@code vosor.events.retry.*}).
 *
 * @param maxAttempts tổng số lần xử lý, tính cả lần đầu; hết lượt thì bỏ hẳn
 * @param initialDelay thời gian chờ sau lần lỗi đầu tiên, gấp đôi sau mỗi lần lỗi tiếp theo
 * @param maxDelay thời gian chờ tối đa giữa hai lần
 */
@ConfigurationProperties("vosor.events.retry")
record EventRetryProperties(int maxAttempts, Duration initialDelay, Duration maxDelay) {

	boolean isExhausted(EventPublication publication) {
		return publication.getCompletionAttempts() >= maxAttempts;
	}

	/** Thời gian chờ sau khi đã xử lý lỗi {@code attempts} lần. */
	Duration delayAfter(int attempts) {
		// Giới hạn số mũ để không tràn số
		Duration delay = initialDelay.multipliedBy(1L << Math.clamp(attempts - 1, 0, 20));
		return delay.compareTo(maxDelay) < 0 ? delay : maxDelay;
	}

}

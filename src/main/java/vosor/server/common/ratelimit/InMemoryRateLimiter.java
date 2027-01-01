package vosor.server.common.ratelimit;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vosor.server.common.RateLimit;
import vosor.server.common.RateLimitExceededException;
import vosor.server.common.RateLimiter;
import vosor.server.common.ScheduledJobRunner;

/**
 * Cửa sổ trượt: trong mọi khoảng dài {@link RateLimit#window()} không có quá {@link RateLimit#permits()} lần gọi.
 *
 * <p>Đếm trong bộ nhớ vì Backend chạy 1 instance (AD-07); khởi động lại Backend thì đếm lại từ đầu.
 */
@Component
class InMemoryRateLimiter implements RateLimiter {

	private final ConcurrentMap<Key, Deque<Long>> calls = new ConcurrentHashMap<>();

	private final ScheduledJobRunner jobs;

	private final LongSupplier nanoTime;

	@Autowired
	InMemoryRateLimiter(ScheduledJobRunner jobs) {
		this(jobs, System::nanoTime);
	}

	InMemoryRateLimiter(ScheduledJobRunner jobs, LongSupplier nanoTime) {
		this.jobs = jobs;
		this.nanoTime = nanoTime;
	}

	@Override
	public void acquire(RateLimit limit, String key) {
		long now = nanoTime.getAsLong();
		AtomicLong waitNanos = new AtomicLong();
		calls.compute(new Key(limit, key), (k, existing) -> {
			Deque<Long> recent = existing != null ? existing : new ArrayDeque<>();
			discardExpired(recent, limit, now);
			if (recent.size() < limit.permits()) {
				recent.addLast(now);
			}
			else {
				waitNanos.set(recent.peekFirst() + limit.window().toNanos() - now);
			}
			return recent;
		});
		if (waitNanos.get() > 0) {
			throw new RateLimitExceededException(Duration.ofNanos(waitNanos.get()));
		}
	}

	/** Giải phóng bộ nhớ của các khóa không còn lần gọi nào trong cửa sổ. */
	@Scheduled(cron = "${vosor.rate-limit.cleanup-cron}", zone = "${vosor.scheduling.zone}")
	void cleanUp() {
		jobs.run("common.cleanup-rate-limits", () -> {
			long now = nanoTime.getAsLong();
			calls.keySet().forEach(key -> calls.computeIfPresent(key, (k, recent) -> {
				discardExpired(recent, k.limit(), now);
				return recent.isEmpty() ? null : recent;
			}));
		});
	}

	int trackedKeys() {
		return calls.size();
	}

	private static void discardExpired(Deque<Long> recent, RateLimit limit, long now) {
		while (!recent.isEmpty() && now - recent.peekFirst() >= limit.window().toNanos()) {
			recent.removeFirst();
		}
	}

	private record Key(RateLimit limit, String value) {
	}

}

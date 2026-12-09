package vosor.server.common.scheduling;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockingTaskExecutor.TaskResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vosor.server.common.ScheduledJobRunner;

/**
 * Cài đặt {@link ScheduledJobRunner} bằng ShedLock. Giám sát mỗi lần chạy qua:
 *
 * <ul>
 *   <li>log: bắt đầu (DEBUG), hoàn tất kèm thời lượng (INFO), bỏ qua vì instance khác giữ khóa (DEBUG), lỗi (ERROR);
 *   <li>metric {@value #DURATION_METRIC} (timer, tag {@code job}, {@code outcome}): số lần chạy và thời lượng;
 *   <li>metric {@value #LAST_SUCCESS_METRIC} (gauge, tag {@code job}): thời điểm hoàn tất gần nhất (epoch giây) trên
 *       instance này, dùng để cảnh báo khi job lâu không chạy.
 * </ul>
 */
@Component
class ShedLockScheduledJobRunner implements ScheduledJobRunner {

	static final String DURATION_METRIC = "vosor.scheduled.job";

	static final String LAST_SUCCESS_METRIC = "vosor.scheduled.job.last.success";

	private static final Logger log = LoggerFactory.getLogger(ShedLockScheduledJobRunner.class);

	private final LockingTaskExecutor executor;

	private final SchedulingProperties properties;

	private final MeterRegistry meters;

	private final Map<String, AtomicLong> lastSuccess = new ConcurrentHashMap<>();

	ShedLockScheduledJobRunner(LockingTaskExecutor executor, SchedulingProperties properties, MeterRegistry meters) {
		this.executor = executor;
		this.properties = properties;
		this.meters = meters;
	}

	@Override
	public Outcome run(String jobName, Runnable task) {
		return run(jobName, properties.defaultLockAtMostFor(), task);
	}

	@Override
	public Outcome run(String jobName, Duration lockAtMostFor, Runnable task) {
		Duration lockAtLeastFor = properties.lockAtLeastFor().compareTo(lockAtMostFor) <= 0
				? properties.lockAtLeastFor()
				: lockAtMostFor;
		LockConfiguration lock = new LockConfiguration(Instant.now(), jobName, lockAtMostFor, lockAtLeastFor);

		long start = System.nanoTime();
		Outcome outcome;
		try {
			TaskResult<Void> result = executor.executeWithLock(() -> {
				log.debug("Job {} bắt đầu", jobName);
				task.run();
				return null;
			}, lock);
			outcome = result.wasExecuted() ? Outcome.COMPLETED : Outcome.SKIPPED;
		}
		catch (RuntimeException ex) {
			outcome = Outcome.FAILED;
			log.error("Job {} lỗi sau {} ms", jobName, elapsedMillis(start), ex);
		}
		catch (Error ex) {
			throw ex;
		}
		catch (Throwable ex) {
			// Runnable không ném checked exception; nhánh này chỉ để thỏa chữ ký của ShedLock
			throw new IllegalStateException(ex);
		}

		long elapsed = System.nanoTime() - start;
		switch (outcome) {
			case COMPLETED -> {
				log.info("Job {} hoàn tất sau {} ms", jobName, TimeUnit.NANOSECONDS.toMillis(elapsed));
				lastSuccessOf(jobName).set(Instant.now().getEpochSecond());
			}
			case SKIPPED -> log.debug("Job {} bỏ qua: instance khác đang giữ khóa", jobName);
			case FAILED -> {
			}
		}
		Timer.builder(DURATION_METRIC)
				.description("Các lần chạy tác vụ định kỳ")
				.tag("job", jobName)
				.tag("outcome", outcome.name().toLowerCase())
				.register(meters)
				.record(elapsed, TimeUnit.NANOSECONDS);
		return outcome;
	}

	private AtomicLong lastSuccessOf(String jobName) {
		return lastSuccess.computeIfAbsent(jobName, name -> {
			AtomicLong value = new AtomicLong();
			Gauge.builder(LAST_SUCCESS_METRIC, value, AtomicLong::get)
					.description("Thời điểm hoàn tất gần nhất của tác vụ định kỳ (epoch giây)")
					.baseUnit("seconds")
					.tag("job", name)
					.register(meters);
			return value;
		});
	}

	private static long elapsedMillis(long start) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
	}

}

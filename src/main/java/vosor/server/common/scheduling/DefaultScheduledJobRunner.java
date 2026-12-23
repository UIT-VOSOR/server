package vosor.server.common.scheduling;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import vosor.server.common.ScheduledJobRunner;

/**
 * Cài đặt {@link ScheduledJobRunner} không khóa (Backend chạy một instance, AD-07). Giám sát mỗi lần chạy qua:
 *
 * <ul>
 *   <li>log: bắt đầu (DEBUG), hoàn tất kèm thời lượng (INFO), lỗi (ERROR);
 *   <li>metric {@value #DURATION_METRIC} (timer, tag {@code job}, {@code outcome}): số lần chạy và thời lượng;
 *   <li>metric {@value #LAST_SUCCESS_METRIC} (gauge, tag {@code job}): thời điểm hoàn tất gần nhất (epoch giây),
 *       dùng để cảnh báo khi job lâu không chạy.
 * </ul>
 */
@Component
class DefaultScheduledJobRunner implements ScheduledJobRunner {

	static final String DURATION_METRIC = "vosor.scheduled.job";

	static final String LAST_SUCCESS_METRIC = "vosor.scheduled.job.last.success";

	private static final Logger log = LoggerFactory.getLogger(DefaultScheduledJobRunner.class);

	private final MeterRegistry meters;

	private final Map<String, AtomicLong> lastSuccess = new ConcurrentHashMap<>();

	DefaultScheduledJobRunner(MeterRegistry meters) {
		this.meters = meters;
	}

	@Override
	public Outcome run(String jobName, Runnable task) {
		long start = System.nanoTime();
		Outcome outcome;
		log.debug("Job {} bắt đầu", jobName);
		try {
			task.run();
			outcome = Outcome.COMPLETED;
		}
		catch (RuntimeException ex) {
			outcome = Outcome.FAILED;
			log.error("Job {} lỗi sau {} ms", jobName, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), ex);
		}

		long elapsed = System.nanoTime() - start;
		if (outcome == Outcome.COMPLETED) {
			log.info("Job {} hoàn tất sau {} ms", jobName, TimeUnit.NANOSECONDS.toMillis(elapsed));
			lastSuccessOf(jobName).set(Instant.now().getEpochSecond());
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

}

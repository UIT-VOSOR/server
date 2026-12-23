package vosor.server.common.scheduling;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import vosor.server.common.ScheduledJobRunner.Outcome;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy job: tác vụ được chạy, lỗi không lan ra ngoài, metric và log có cấu trúc ghi nhận từng lần chạy.
 */
class ScheduledJobRunnerTests {

	final MeterRegistry meters = new SimpleMeterRegistry();

	final DefaultScheduledJobRunner jobs = new DefaultScheduledJobRunner(meters);

	@Test
	void runsTaskAndRecordsSuccess() {
		AtomicBoolean ran = new AtomicBoolean();

		Outcome outcome = jobs.run("test.job", () -> ran.set(true));

		assertThat(outcome).isEqualTo(Outcome.COMPLETED);
		assertThat(ran).isTrue();
		assertThat(runCount("test.job", "completed")).isEqualTo(1);
		assertThat(meters.get(DefaultScheduledJobRunner.LAST_SUCCESS_METRIC).tag("job", "test.job").gauge().value())
				.isGreaterThan(0);
	}

	@Test
	void reportsFailureWithoutPropagatingIt() {
		Outcome outcome = jobs.run("test.failing", () -> {
			throw new IllegalStateException("Lỗi giả lập");
		});

		assertThat(outcome).isEqualTo(Outcome.FAILED);
		assertThat(runCount("test.failing", "failed")).isEqualTo(1);
		assertThat(meters.find(DefaultScheduledJobRunner.LAST_SUCCESS_METRIC).tag("job", "test.failing").gauge())
				.isNull();
	}

	@Test
	void runsAgainOnEveryCall() {
		jobs.run("test.repeated", () -> {
		});
		Outcome second = jobs.run("test.repeated", () -> {
		});

		assertThat(second).isEqualTo(Outcome.COMPLETED);
		assertThat(runCount("test.repeated", "completed")).isEqualTo(2);
	}

	@Test
	void failureIsRetriedOnNextRun() {
		AtomicBoolean failNext = new AtomicBoolean(true);
		Runnable task = () -> {
			if (failNext.getAndSet(false)) {
				throw new IllegalStateException("Lỗi lần đầu");
			}
		};

		assertThat(jobs.run("test.retry", task)).isEqualTo(Outcome.FAILED);
		assertThat(jobs.run("test.retry", task)).isEqualTo(Outcome.COMPLETED);
	}

	@Test
	void logsStructuredKeyValuesForEachRun() {
		Logger logger = (Logger) LoggerFactory.getLogger(DefaultScheduledJobRunner.class);
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		try {
			jobs.run("test.logged", () -> {
			});
			jobs.run("test.logged", () -> {
				throw new IllegalStateException("Lỗi giả lập");
			});
		}
		finally {
			logger.detachAppender(appender);
		}

		assertThat(appender.list).filteredOn(event -> event.getKeyValuePairs() != null)
				.extracting(ScheduledJobRunnerTests::keyValues)
				.anySatisfy(kv -> assertThat(kv).containsEntry("job", "test.logged")
						.containsEntry("outcome", "completed").containsKey("duration_ms"))
				.anySatisfy(kv -> assertThat(kv).containsEntry("job", "test.logged")
						.containsEntry("outcome", "failed").containsKey("duration_ms"));
	}

	private static Map<String, Object> keyValues(ILoggingEvent event) {
		return event.getKeyValuePairs().stream().collect(Collectors.toMap(kv -> kv.key, kv -> kv.value));
	}

	private long runCount(String job, String outcome) {
		return meters.get(DefaultScheduledJobRunner.DURATION_METRIC)
				.tags("job", job, "outcome", outcome)
				.timer()
				.count();
	}

}

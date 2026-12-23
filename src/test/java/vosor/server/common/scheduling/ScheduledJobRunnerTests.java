package vosor.server.common.scheduling;

import java.util.concurrent.atomic.AtomicBoolean;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import vosor.server.common.ScheduledJobRunner.Outcome;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy job: tác vụ được chạy, lỗi không lan ra ngoài, metric ghi nhận từng lần chạy.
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

	private long runCount(String job, String outcome) {
		return meters.get(DefaultScheduledJobRunner.DURATION_METRIC)
				.tags("job", job, "outcome", outcome)
				.timer()
				.count();
	}

}

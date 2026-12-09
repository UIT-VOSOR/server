package vosor.server.common.scheduling;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import io.micrometer.core.instrument.MeterRegistry;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import vosor.server.TestcontainersConfiguration;
import vosor.server.common.ScheduledJobRunner;
import vosor.server.common.ScheduledJobRunner.Outcome;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy job dưới khóa ShedLock trên PostgreSQL thật: chạy khi giành được khóa, bỏ qua khi instance khác đang giữ
 * khóa, lỗi của tác vụ không lan ra ngoài, và metric ghi nhận từng lần chạy.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ScheduledJobRunnerTests {

	@Autowired
	ScheduledJobRunner jobs;

	@Autowired
	LockProvider locks;

	@Autowired
	MeterRegistry meters;

	@Autowired
	JdbcClient jdbc;

	@Test
	void runsTaskWhileHoldingLock() {
		String job = uniqueJobName();
		AtomicBoolean lockedDuringRun = new AtomicBoolean();

		Outcome outcome = jobs.run(job, () -> lockedDuringRun.set(isLockedInDatabase(job)));

		assertThat(outcome).isEqualTo(Outcome.COMPLETED);
		assertThat(lockedDuringRun).isTrue();
		assertThat(runCount(job, "completed")).isEqualTo(1);
		assertThat(meters.get(ShedLockScheduledJobRunner.LAST_SUCCESS_METRIC).tag("job", job).gauge().value())
				.isGreaterThan(0);
	}

	@Test
	void skipsTaskWhenAnotherInstanceHoldsLock() {
		String job = uniqueJobName();
		SimpleLock heldByOtherInstance = locks
				.lock(new LockConfiguration(Instant.now(), job, Duration.ofMinutes(1), Duration.ZERO))
				.orElseThrow();
		AtomicBoolean ran = new AtomicBoolean();
		try {
			Outcome outcome = jobs.run(job, () -> ran.set(true));

			assertThat(outcome).isEqualTo(Outcome.SKIPPED);
			assertThat(ran).isFalse();
			assertThat(runCount(job, "skipped")).isEqualTo(1);
		}
		finally {
			heldByOtherInstance.unlock();
		}
	}

	@Test
	void reportsFailureWithoutPropagatingIt() {
		String job = uniqueJobName();

		Outcome outcome = jobs.run(job, () -> {
			throw new IllegalStateException("Lỗi giả lập");
		});

		assertThat(outcome).isEqualTo(Outcome.FAILED);
		assertThat(runCount(job, "failed")).isEqualTo(1);
		assertThat(meters.find(ShedLockScheduledJobRunner.LAST_SUCCESS_METRIC).tag("job", job).gauge()).isNull();
	}

	@Test
	void keepsLockForAtLeastConfiguredTimeToAvoidDuplicateRunsOnClockSkew() {
		String job = uniqueJobName();
		AtomicBoolean ranAgain = new AtomicBoolean();

		jobs.run(job, () -> {
		});
		Outcome second = jobs.run(job, () -> ranAgain.set(true));

		assertThat(second).isEqualTo(Outcome.SKIPPED);
		assertThat(ranAgain).isFalse();
	}

	private boolean isLockedInDatabase(String job) {
		return jdbc.sql("select lock_until > now() from shedlock where name = ?")
				.param(job).query(Boolean.class).optional().orElse(false);
	}

	private long runCount(String job, String outcome) {
		return meters.get(ShedLockScheduledJobRunner.DURATION_METRIC)
				.tags("job", job, "outcome", outcome)
				.timer()
				.count();
	}

	private static String uniqueJobName() {
		return "test." + UUID.randomUUID();
	}

}

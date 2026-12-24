package vosor.server.common.events;

import java.time.Duration;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EventRetryPropertiesTests {

	@Test
	void delayDoublesUpToMaximum() {
		EventRetryProperties retry = new EventRetryProperties(8, Duration.ofMinutes(1), Duration.ofHours(1));

		assertThat(IntStream.of(0, 1, 2, 3, 6, 7, 1000).mapToObj(retry::delayAfter).map(Duration::toMinutes))
				.containsExactly(1L, 1L, 2L, 4L, 32L, 60L, 60L);
	}

}

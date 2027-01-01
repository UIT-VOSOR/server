package vosor.server.common.realtime;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RealtimeTicketsTests {

	private final AtomicLong clock = new AtomicLong();

	private final RealtimeTickets tickets = new RealtimeTickets(Duration.ofSeconds(30), clock::get);

	@Test
	void ticketWorksOnce() {
		String ticket = tickets.issue(7);

		assertThat(tickets.redeem(ticket)).hasValue(7);
		assertThat(tickets.redeem(ticket)).isEmpty();
	}

	@Test
	void ticketExpires() {
		String early = tickets.issue(1);
		clock.addAndGet(Duration.ofSeconds(10).toNanos());
		String late = tickets.issue(2);

		clock.addAndGet(Duration.ofSeconds(20).toNanos());

		assertThat(tickets.redeem(early)).isEmpty();
		assertThat(tickets.redeem(late)).hasValue(2);
	}

}

package vosor.server.common.realtime;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;
import java.util.function.LongSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Vé kết nối STOMP dùng một lần. Web cần vé vì token phiên nằm trong cookie HttpOnly, JavaScript không đọc được để gửi
 * trong frame CONNECT.
 *
 * <p>Vé chỉ trỏ tới phiên đăng nhập, quyền được đọc lại khi dùng. Giữ trong bộ nhớ vì Backend chạy 1 instance (AD-07).
 */
@Component
class RealtimeTickets {

	private static final int TICKET_BYTES = 32;

	private final SecureRandom random = new SecureRandom();

	/** Mọi vé cùng thời hạn nên thứ tự thêm vào cũng là thứ tự hết hạn. */
	private final Map<String, Ticket> tickets = new LinkedHashMap<>();

	private final Duration timeToLive;

	private final LongSupplier nanoTime;

	@Autowired
	RealtimeTickets(RealtimeProperties properties) {
		this(properties.ticketTtl(), System::nanoTime);
	}

	RealtimeTickets(Duration timeToLive, LongSupplier nanoTime) {
		this.timeToLive = timeToLive;
		this.nanoTime = nanoTime;
	}

	/** @param loginSessionId id trong {@code login_sessions} */
	synchronized String issue(long loginSessionId) {
		discardExpired();
		byte[] bytes = new byte[TICKET_BYTES];
		random.nextBytes(bytes);
		String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		tickets.put(value, new Ticket(loginSessionId, nanoTime.getAsLong()));
		return value;
	}

	/** @return id phiên đăng nhập; rỗng nếu vé sai, đã dùng hoặc hết hạn */
	synchronized OptionalLong redeem(String value) {
		discardExpired();
		Ticket ticket = tickets.remove(value);
		return ticket != null ? OptionalLong.of(ticket.loginSessionId()) : OptionalLong.empty();
	}

	Duration timeToLive() {
		return timeToLive;
	}

	private void discardExpired() {
		long now = nanoTime.getAsLong();
		var iterator = tickets.values().iterator();
		while (iterator.hasNext() && now - iterator.next().issuedAt() >= timeToLive.toNanos()) {
			iterator.remove();
		}
	}

	private record Ticket(long loginSessionId, long issuedAt) {
	}

}

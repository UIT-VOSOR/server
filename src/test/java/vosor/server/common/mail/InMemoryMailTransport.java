package vosor.server.common.mail;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** Giữ email trong bộ nhớ thay vì gửi đi. */
public class InMemoryMailTransport implements MailTransport {

	private final List<SentEmail> sent = new CopyOnWriteArrayList<>();

	private final AtomicInteger failures = new AtomicInteger();

	public record SentEmail(String to, String subject, String text) {
	}

	@Override
	public void deliver(String to, RenderedEmail email) {
		if (failures.getAndUpdate(count -> Math.max(0, count - 1)) > 0) {
			throw new EmailDeliveryException(new IllegalStateException("lỗi giả lập"));
		}
		sent.add(new SentEmail(to, email.subject(), email.text()));
	}

	public List<SentEmail> sentTo(String to) {
		return sent.stream().filter(email -> email.to().equals(to)).toList();
	}

	/** Làm {@code count} lần gửi tiếp theo bị lỗi. */
	public void failNext(int count) {
		failures.set(count);
	}

}

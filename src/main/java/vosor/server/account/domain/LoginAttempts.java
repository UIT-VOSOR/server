package vosor.server.account.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;

import org.jspecify.annotations.Nullable;

/**
 * Các lần thử đăng nhập của một email (UC02-BR1): sai mật khẩu 5 lần trong 15 phút thì khóa đăng nhập 15 phút.
 *
 * <p>Mỗi lần thử được tính ngay khi bắt đầu, trước khi so mật khẩu, để nhiều request gửi đồng thời không vượt được
 * giới hạn. Đăng nhập đúng thì bỏ toàn bộ đối tượng này. Không an toàn đa luồng, nơi gọi phải tự đồng bộ.
 */
public final class LoginAttempts {

	public static final int MAX_FAILURES = 5;

	public static final Duration WINDOW = Duration.ofMinutes(15);

	public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

	private final Deque<Instant> attempts = new ArrayDeque<>();

	private @Nullable Instant lockedUntil;

	/** Ghi nhận một lần thử mới; trả về {@code false} nếu đang bị khóa và không được kiểm tra mật khẩu. */
	public boolean tryBegin(Instant now) {
		discardExpired(now);
		if (lockedUntil != null || attempts.size() >= MAX_FAILURES) {
			return false;
		}
		attempts.addLast(now);
		return true;
	}

	/** Lần thử vừa bắt đầu là sai mật khẩu; trả về {@code true} nếu email bị khóa từ đây. */
	public boolean fail(Instant now) {
		discardExpired(now);
		if (lockedUntil == null && attempts.size() >= MAX_FAILURES) {
			lockedUntil = now.plus(LOCK_DURATION);
		}
		return lockedUntil != null;
	}

	/** Không còn gì cần nhớ, có thể bỏ khỏi bộ nhớ. */
	public boolean isExpired(Instant now) {
		discardExpired(now);
		return lockedUntil == null && attempts.isEmpty();
	}

	private void discardExpired(Instant now) {
		if (lockedUntil != null && !now.isBefore(lockedUntil)) {
			lockedUntil = null;
			attempts.clear();
		}
		while (!attempts.isEmpty() && !attempts.peekFirst().plus(WINDOW).isAfter(now)) {
			attempts.removeFirst();
		}
	}

}

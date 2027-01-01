package vosor.server.account.application;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Component;

import vosor.server.account.domain.LoginAttempts;
import vosor.server.common.SessionRealm;

/**
 * Khóa tạm đăng nhập theo email, tính riêng cho tổ chức và Quản trị viên. Áp dụng cả với email không tồn tại để không
 * lộ email nào có tài khoản.
 *
 * <p>Đếm trong bộ nhớ vì Backend chạy 1 instance (AD-07); khởi động lại Backend thì bộ đếm về 0.
 */
@Component
class LoginThrottle {

	private final ConcurrentMap<Key, LoginAttempts> attempts = new ConcurrentHashMap<>();

	/** Trả về {@code false} nếu email đang bị khóa. */
	boolean tryBegin(SessionRealm realm, String email, Instant now) {
		AtomicBoolean allowed = new AtomicBoolean();
		attempts.compute(new Key(realm, email), (key, current) -> {
			LoginAttempts entry = current != null ? current : new LoginAttempts();
			allowed.set(entry.tryBegin(now));
			return entry;
		});
		return allowed.get();
	}

	/** Trả về {@code true} nếu lần sai này làm email bị khóa. */
	boolean fail(SessionRealm realm, String email, Instant now) {
		AtomicBoolean locked = new AtomicBoolean();
		attempts.computeIfPresent(new Key(realm, email), (key, entry) -> {
			locked.set(entry.fail(now));
			return entry;
		});
		return locked.get();
	}

	void succeed(SessionRealm realm, String email) {
		attempts.remove(new Key(realm, email));
	}

	/** Giải phóng bộ nhớ của các email không còn bị tính. */
	void discardExpired(Instant now) {
		attempts.keySet().forEach(key -> attempts.computeIfPresent(key,
				(k, entry) -> entry.isExpired(now) ? null : entry));
	}

	private record Key(SessionRealm realm, String email) {
	}

}

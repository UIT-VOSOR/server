package vosor.server.common.realtime;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.RealtimeConnections;
import vosor.server.common.UserRole;

/**
 * Các kết nối đang mở và giới hạn số lượng (ASR-02). Kết nối đi qua hai bước: {@link #open} khi WebSocket mở, rồi
 * {@link #identify} khi frame CONNECT cho biết là tài khoản nào hay Khách.
 *
 * <p>Tối đa khoảng một nghìn phần tử nên đếm bằng cách duyệt, không giữ thêm bộ đếm có thể lệch. Kết nối luôn được đóng
 * bên ngoài khóa, vì đóng có thể phải chờ client chậm.
 */
@Component
class ConnectionRegistry implements RealtimeConnections {

	/** Client không được tự kết nối lại khi nhận mã này, nếu không các tab sẽ thay nhau đẩy kết nối của nhau ra. */
	static final CloseStatus SESSION_REPLACED = new CloseStatus(4001, "SESSION_REPLACED");

	/** Phiên đăng nhập đã đóng: đăng xuất hoặc đặt lại mật khẩu. */
	static final CloseStatus LOGGED_OUT = new CloseStatus(4002, "LOGGED_OUT");

	/** Client chỉ còn kết nối lại được với tư cách Khách. */
	static final CloseStatus ACCOUNT_BLOCKED = new CloseStatus(4003, "ACCOUNT_BLOCKED");

	private static final Logger log = LoggerFactory.getLogger(ConnectionRegistry.class);

	private final RealtimeProperties limits;

	/** Theo thứ tự mở, cũ nhất ở đầu. */
	private final Map<String, Connection> connections = new LinkedHashMap<>();

	ConnectionRegistry(RealtimeProperties limits) {
		this.limits = limits;
	}

	/** @return {@code false} nếu server đã đủ kết nối, hoặc IP có quá nhiều kết nối chưa gửi CONNECT */
	synchronized boolean open(WebSocketSession socket, String ip) {
		if (connections.size() >= limits.maxSessions()
				|| count(c -> c.owner() == null && c.ip().equals(ip)) >= limits.maxGuestSessionsPerIp()) {
			return false;
		}
		connections.put(socket.getId(), new Connection(socket, ip, null));
		return true;
	}

	/**
	 * Gắn kết nối với người dùng.
	 *
	 * @param user {@code null} là Khách
	 * @throws BusinessException nếu đã CONNECT trước đó, hoặc Khách vượt giới hạn
	 */
	void identify(String id, @Nullable AuthenticatedUser user) {
		List<Connection> replaced;
		synchronized (this) {
			Connection connection = connections.get(id);
			if (connection == null || connection.owner() != null) {
				throw new BusinessException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "Kết nối đã được xác thực hoặc đã đóng.");
			}
			Owner owner = Owner.of(user);
			if (user == null) {
				requireGuestSlot(connection.ip());
			}
			connections.put(id, new Connection(connection.socket(), connection.ip(), owner));
			replaced = user != null ? removeOldest(owner, id) : List.of();
		}
		replaced.forEach(connection -> close(connection, SESSION_REPLACED));
	}

	/** @return chủ kết nối; {@code null} nếu chưa CONNECT hoặc đã bị đóng */
	synchronized @Nullable Owner ownerOf(String id) {
		Connection connection = connections.get(id);
		return connection != null ? connection.owner() : null;
	}

	synchronized void remove(String id) {
		connections.remove(id);
	}

	@Override
	public void closeBlockedAccount(long accountId) {
		closeAll(owner -> !owner.admin() && !owner.isGuest() && owner.userId() == accountId, ACCOUNT_BLOCKED);
	}

	@Override
	public void closeLoginSessions(Collection<Long> sessionIds) {
		closeAll(owner -> !owner.isGuest() && sessionIds.contains(owner.loginSessionId()), LOGGED_OUT);
	}

	synchronized int size() {
		return connections.size();
	}

	private void closeAll(Predicate<Owner> condition, CloseStatus status) {
		List<Connection> closing;
		synchronized (this) {
			closing = connections.values().stream().filter(c -> c.owner() != null && condition.test(c.owner())).toList();
			closing.forEach(connection -> connections.remove(connection.socket().getId()));
		}
		closing.forEach(connection -> close(connection, status));
	}

	private void requireGuestSlot(String ip) {
		if (count(c -> c.isGuest() && c.ip().equals(ip)) >= limits.maxGuestSessionsPerIp()
				|| count(Connection::isGuest) >= limits.maxGuestSessions()) {
			throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_GUEST_SESSIONS",
					"Đã đủ số kết nối dành cho Khách. Vui lòng thử lại sau.");
		}
	}

	/** Không tính kết nối vừa CONNECT, kể cả khi WebSocket của nó mở trước các kết nối khác. */
	private List<Connection> removeOldest(Owner owner, String newestId) {
		List<Connection> others = new ArrayList<>(connections.values().stream()
				.filter(c -> c.owner() != null && c.owner().isSameUser(owner) && !c.socket().getId().equals(newestId))
				.toList());
		List<Connection> oldest = others.subList(0, Math.max(0, others.size() + 1 - limits.maxSessionsPerAccount()));
		oldest.forEach(connection -> connections.remove(connection.socket().getId()));
		return oldest;
	}

	private long count(Predicate<Connection> condition) {
		return connections.values().stream().filter(condition).count();
	}

	private static void close(Connection connection, CloseStatus status) {
		try {
			connection.socket().close(status);
		}
		catch (IOException | RuntimeException ex) {
			// Client đã mất kết nối; container tự dọn socket
			log.debug("Không đóng được kết nối {}", connection.socket().getId(), ex);
		}
	}

	/** @param owner {@code null} khi chưa nhận frame CONNECT hợp lệ */
	private record Connection(WebSocketSession socket, String ip, @Nullable Owner owner) {

		boolean isGuest() {
			return owner != null && owner.isGuest();
		}

	}

	/**
	 * @param admin {@code userId} là id trong {@code admins}, có thể trùng với id trong {@code accounts}
	 * @param loginSessionId phiên đăng nhập, dùng để đọc lại quyền; cả ba giá trị là 0 với Khách
	 */
	record Owner(boolean admin, long userId, long loginSessionId) {

		private static final Owner GUEST = new Owner(false, 0, 0);

		static Owner of(@Nullable AuthenticatedUser user) {
			return user == null ? GUEST : new Owner(user.role() == UserRole.ADMIN, user.id(), user.sessionId());
		}

		boolean isGuest() {
			return equals(GUEST);
		}

		boolean isSameUser(Owner other) {
			return admin == other.admin && userId == other.userId;
		}

	}

}

package vosor.server.common.realtime;

import java.util.Map;
import java.util.OptionalLong;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.SessionAuthenticator;
import vosor.server.common.TopicAccess;
import vosor.server.common.realtime.ConnectionRegistry.Owner;

/**
 * Kiểm tra mọi frame client gửi lên. Lỗi ném ở đây thành frame ERROR ({@link StompErrorHandler}) và kết nối bị đóng.
 *
 * <ul>
 * <li>CONNECT: vé (Web), token (Mobile), hoặc không gửi gì (Khách). Gửi sai thì bị từ chối, không hạ xuống Khách.</li>
 * <li>SUBSCRIBE: đích đúng dạng {@code /topic/<loại>/<id>} nên không thể có wildcard, và {@link TopicAccess} cho
 * phép; hoặc đúng đích {@value #USER_NOTIFICATIONS} nếu không phải Khách. Quyền luôn đọc lại từ CSDL vì kết nối sống lâu hơn trạng thái lúc CONNECT.</li>
 * <li>SEND và các frame khác: từ chối, mọi thao tác ghi đi qua REST.</li>
 * </ul>
 */
@Component
class StompAccessInterceptor implements ChannelInterceptor {

	static final String TICKET_HEADER = "ticket";

	/** Spring đổi thành đích riêng của từng kết nối, nên client không nghe được thông báo của người khác. */
	static final String USER_NOTIFICATIONS = "/user" + StompUser.NOTIFICATIONS;

	private static final String BEARER_PREFIX = "Bearer ";

	private static final Pattern DESTINATION = Pattern.compile("/topic/([a-z][a-z-]*)/([1-9]\\d{0,17})");

	private final RealtimeTickets tickets;

	private final SessionAuthenticator authenticator;

	private final ConnectionRegistry connections;

	private final Map<String, TopicAccess> topics;

	StompAccessInterceptor(RealtimeTickets tickets, SessionAuthenticator authenticator,
			ConnectionRegistry connections, ObjectProvider<TopicAccess> topics) {
		this.tickets = tickets;
		this.authenticator = authenticator;
		this.connections = connections;
		this.topics = topics.stream().collect(Collectors.toUnmodifiableMap(TopicAccess::topic, Function.identity()));
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		StompHeaderAccessor frame = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (frame == null || frame.isHeartbeat()) {
			return message;
		}
		StompCommand command = frame.getCommand();
		switch (command) {
			case CONNECT, STOMP -> connect(frame);
			case SUBSCRIBE -> subscribe(frame);
			// DISCONNECT cũng do Spring tự tạo khi WebSocket đóng
			case UNSUBSCRIBE, DISCONNECT -> {
			}
			case null, default -> throw new BusinessException(HttpStatus.FORBIDDEN, "FRAME_NOT_ALLOWED",
					"Client chỉ được SUBSCRIBE; thao tác ghi đi qua REST.");
		}
		return message;
	}

	private void connect(StompHeaderAccessor frame) {
		String ticket = takeHeader(frame, TICKET_HEADER);
		String authorization = takeHeader(frame, HttpHeaders.AUTHORIZATION);
		String id = frame.getSessionId();
		if (ticket == null && authorization == null) {
			connections.identify(id, null);
			return;
		}
		AuthenticatedUser user = requireNotBlocked(authenticate(ticket, authorization));
		connections.identify(id, user);
		// Đọc lại sau khi đã ghi nhận kết nối: nếu tài khoản bị chặn hay phiên bị đóng đúng lúc này thì
		// hoặc bước này thấy, hoặc ConnectionRegistry thấy kết nối để đóng
		currentUser(user.sessionId());
		frame.setUser(StompUser.of(user));
	}

	private AuthenticatedUser authenticate(@Nullable String ticket, @Nullable String authorization) {
		if (ticket != null && authorization != null) {
			throw unauthenticated();
		}
		if (ticket != null) {
			OptionalLong loginSession = tickets.redeem(ticket);
			return loginSession.stream().boxed().findFirst().flatMap(authenticator::findActive)
					.orElseThrow(StompAccessInterceptor::unauthenticated);
		}
		if (!authorization.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
			throw unauthenticated();
		}
		return authenticator.authenticate(authorization.substring(BEARER_PREFIX.length()).trim())
				.orElseThrow(StompAccessInterceptor::unauthenticated);
	}

	private void subscribe(StompHeaderAccessor frame) {
		Owner owner = connections.ownerOf(frame.getSessionId());
		if (owner == null) {
			throw unauthenticated();
		}
		AuthenticatedUser user = owner.isGuest() ? null : currentUser(owner.loginSessionId());
		String destination = frame.getDestination();
		if (user != null && USER_NOTIFICATIONS.equals(destination)) {
			return;
		}
		Matcher matcher = DESTINATION.matcher(destination != null ? destination : "");
		TopicAccess topic = matcher.matches() ? topics.get(matcher.group(1)) : null;
		// Cùng một lỗi cho đích không tồn tại và đích không có quyền, để không lộ đối tượng
		if (topic == null || !topic.canSubscribe(Long.parseLong(matcher.group(2)), user)) {
			throw new BusinessException(HttpStatus.FORBIDDEN, "SUBSCRIBE_DENIED",
					"Đích không tồn tại hoặc bạn không có quyền xem.");
		}
	}

	private AuthenticatedUser currentUser(long loginSessionId) {
		return requireNotBlocked(authenticator.findActive(loginSessionId)
				.orElseThrow(StompAccessInterceptor::unauthenticated));
	}

	private static AuthenticatedUser requireNotBlocked(AuthenticatedUser user) {
		if (user.isBlocked()) {
			throw new BusinessException(HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED",
					"Tài khoản của bạn đang bị chặn. Bạn chỉ có quyền xem như Khách.");
		}
		return user;
	}

	/** Đọc rồi xóa header, để vé và token không đi tiếp vào broker hay log. */
	private static @Nullable String takeHeader(StompHeaderAccessor frame, String name) {
		String value = frame.getFirstNativeHeader(name);
		frame.removeNativeHeader(name);
		return value;
	}

	private static BusinessException unauthenticated() {
		return new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
				"Vé hoặc token không hợp lệ, đã dùng hoặc đã hết hạn.");
	}

}

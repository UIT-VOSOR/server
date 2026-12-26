package vosor.server.common.realtime;

import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

/** Ghi nhận WebSocket mở và đóng; từ chối (mã 1013) khi hết chỗ. */
class ConnectionTrackingHandler extends WebSocketHandlerDecorator {

	static final String CLIENT_IP = "vosor.clientIp";

	private static final String ACCEPTED = "vosor.accepted";

	private final ConnectionRegistry connections;

	ConnectionTrackingHandler(WebSocketHandler delegate, ConnectionRegistry connections) {
		super(delegate);
		this.connections = connections;
	}

	@Override
	public void afterConnectionEstablished(WebSocketSession session) throws Exception {
		if (!connections.open(session, (String) session.getAttributes().get(CLIENT_IP))) {
			session.close(CloseStatus.SERVICE_OVERLOAD);
			return;
		}
		session.getAttributes().put(ACCEPTED, true);
		super.afterConnectionEstablished(session);
	}

	@Override
	public void handleMessage(WebSocketSession session, WebSocketMessage<?> message) throws Exception {
		if (isAccepted(session)) {
			super.handleMessage(session, message);
		}
	}

	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
		connections.remove(session.getId());
		if (isAccepted(session)) {
			super.afterConnectionClosed(session, status);
		}
	}

	private static boolean isAccepted(WebSocketSession session) {
		return session.getAttributes().containsKey(ACCEPTED);
	}

}

package vosor.server.account.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

import vosor.server.account.AccountBlockedEvent;
import vosor.server.account.LoginSessionsClosedEvent;
import vosor.server.common.RealtimeConnections;

/**
 * Đóng kết nối STOMP khi quyền dùng nó không còn: tổ chức bị chặn (ASR-07), đăng xuất, đặt lại mật khẩu. Chạy sau commit,
 * nên client không kết nối lại được bằng phiên cũ.
 */
@Component
class RealtimeDisconnectListener {

	private final RealtimeConnections connections;

	RealtimeDisconnectListener(RealtimeConnections connections) {
		this.connections = connections;
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(AccountBlockedEvent event) {
		connections.closeBlockedAccount(event.accountId());
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(LoginSessionsClosedEvent event) {
		connections.closeLoginSessions(event.sessionIds());
	}

}

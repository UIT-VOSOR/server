package vosor.server.common;

import java.util.Collection;

/** Các kết nối STOMP đang mở. */
public interface RealtimeConnections {

	/** Đóng mọi kết nối của tài khoản tổ chức vừa bị chặn. */
	void closeBlockedAccount(long accountId);

	/** Đóng các kết nối mở bằng những phiên đăng nhập vừa bị đóng, của tổ chức hoặc Quản trị viên. */
	void closeLoginSessions(Collection<Long> sessionIds);

}

package vosor.server.common.realtime;

import java.security.Principal;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.UserRole;

/**
 * Danh tính của kết nối, để Spring chuyển đích {@code /user/**} tới đúng người. Tên có tiền tố vì id của {@code admins}
 * và {@code accounts} có thể trùng nhau.
 */
record StompUser(String getName) implements Principal {

	/** Client nghe ở {@code /user/queue/notifications}. */
	static final String NOTIFICATIONS = "/queue/notifications";

	static StompUser of(AuthenticatedUser user) {
		return user.role() == UserRole.ADMIN ? new StompUser("admin:" + user.id()) : ofAccount(user.id());
	}

	static StompUser ofAccount(long accountId) {
		return new StompUser("account:" + accountId);
	}

}

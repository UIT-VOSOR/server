package vosor.server.administration.application.port;

import vosor.server.administration.application.NewNotification;
import vosor.server.administration.application.NotificationData;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;

/** Thông báo gửi tới tổ chức ({@code notifications}). */
public interface NotificationRepository {

	/** Bỏ qua nếu tổ chức đã có thông báo của cùng sự kiện. */
	void createIfAbsent(NewNotification notification);

	/** Mới nhất trước. */
	CursorPage<NotificationData> findByAccount(long accountId, CursorPageRequest page);

	long countUnread(long accountId);

	/** @return {@code false} nếu tổ chức không có thông báo này; đã đọc từ trước vẫn là {@code true} */
	boolean markRead(long accountId, long notificationId);

}

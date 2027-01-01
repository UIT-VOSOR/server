package vosor.server.administration.application.port;

import java.util.Optional;

import vosor.server.administration.application.NewNotification;
import vosor.server.administration.application.NotificationData;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;

/** Thông báo gửi tới tổ chức ({@code notifications}). */
public interface NotificationRepository {

	/** @return id thông báo mới; rỗng nếu tổ chức đã có thông báo của cùng sự kiện */
	Optional<Long> createIfAbsent(NewNotification notification);

	Optional<NotificationData> find(long notificationId);

	/** Mới nhất trước. */
	CursorPage<NotificationData> findByAccount(long accountId, CursorPageRequest page);

	long countUnread(long accountId);

	/** @return {@code false} nếu tổ chức không có thông báo này; đã đọc từ trước vẫn là {@code true} */
	boolean markRead(long accountId, long notificationId);

}

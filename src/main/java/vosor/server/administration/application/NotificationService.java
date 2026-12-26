package vosor.server.administration.application;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.administration.application.port.NotificationRepository;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.ResourceNotFoundException;

/** Tổ chức xem thông báo của mình (UC36). */
@Service
@Transactional(readOnly = true)
public class NotificationService {

	private final NotificationRepository notifications;

	NotificationService(NotificationRepository notifications) {
		this.notifications = notifications;
	}

	public CursorPage<NotificationData> list(long accountId, CursorPageRequest page) {
		return notifications.findByAccount(accountId, page);
	}

	public Optional<NotificationData> find(long notificationId) {
		return notifications.find(notificationId);
	}

	public long countUnread(long accountId) {
		return notifications.countUnread(accountId);
	}

	@Transactional
	public void markRead(long accountId, long notificationId) {
		if (!notifications.markRead(accountId, notificationId)) {
			throw new ResourceNotFoundException("thông báo", notificationId);
		}
	}

}

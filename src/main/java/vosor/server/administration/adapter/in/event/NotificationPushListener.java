package vosor.server.administration.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

import vosor.server.administration.NotificationCreatedEvent;
import vosor.server.administration.adapter.in.web.NotificationResponse;
import vosor.server.administration.application.NotificationService;
import vosor.server.common.RealtimePublisher;

/**
 * Đẩy thông báo mới tới client đang kết nối, cùng cấu trúc với REST. Sự kiện được phát lại thì client có thể nhận trùng,
 * phân biệt bằng id.
 */
@Component
class NotificationPushListener {

	private final NotificationService notifications;

	private final RealtimePublisher realtime;

	NotificationPushListener(NotificationService notifications, RealtimePublisher realtime) {
		this.notifications = notifications;
		this.realtime = realtime;
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(NotificationCreatedEvent event) {
		notifications.find(event.notificationId()).map(NotificationResponse::of)
				.ifPresent(notification -> realtime.sendNotification(event.accountId(), notification));
	}

}

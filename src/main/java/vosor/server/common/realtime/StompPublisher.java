package vosor.server.common.realtime;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import vosor.server.common.RealtimePublisher;

@Component
class StompPublisher implements RealtimePublisher {

	private final SimpMessagingTemplate broker;

	StompPublisher(SimpMessagingTemplate broker) {
		this.broker = broker;
	}

	@Override
	public void sendToTopic(String topic, long id, Object payload) {
		broker.convertAndSend("/topic/" + topic + "/" + id, payload);
	}

	@Override
	public void sendNotification(long accountId, Object notification) {
		broker.convertAndSendToUser(StompUser.ofAccount(accountId).getName(), StompUser.NOTIFICATIONS, notification);
	}

}

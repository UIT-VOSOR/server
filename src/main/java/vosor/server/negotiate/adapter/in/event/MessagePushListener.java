package vosor.server.negotiate.adapter.in.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;

import vosor.server.common.RealtimePublisher;
import vosor.server.negotiate.MessageSentEvent;
import vosor.server.negotiate.adapter.in.web.MessageResponse;
import vosor.server.negotiate.application.ChatService;

/** Đẩy tin nhắn đã lưu tới hai thành viên đang nghe hội thoại (UC23-BR5), cùng cấu trúc với REST. */
@Component
class MessagePushListener {

	private final ChatService chat;

	private final RealtimePublisher realtime;

	MessagePushListener(ChatService chat, RealtimePublisher realtime) {
		this.chat = chat;
		this.realtime = realtime;
	}

	@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
	void on(MessageSentEvent event) {
		chat.findMessage(event.messageId()).map(MessageResponse::of)
				.ifPresent(message -> realtime.sendToTopic("conversations", event.conversationId(), message));
	}

}

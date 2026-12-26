package vosor.server.negotiate.adapter.in.web;

import java.time.Instant;

import vosor.server.negotiate.application.MessageData;

/** Dùng chung cho REST và {@code /topic/conversations/{id}}. */
public record MessageResponse(long id, long conversationId, long senderAccountId, String content, Instant sentAt) {

	public static MessageResponse of(MessageData message) {
		return new MessageResponse(message.id(), message.conversationId(), message.senderAccountId(),
				message.content(), message.sentAt());
	}

	/** Nội dung chat là riêng tư, không để lọt vào log. */
	@Override
	public String toString() {
		return "MessageResponse[id=%d, conversationId=%d]".formatted(id, conversationId);
	}

}

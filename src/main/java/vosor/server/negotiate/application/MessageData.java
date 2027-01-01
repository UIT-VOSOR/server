package vosor.server.negotiate.application;

import java.time.Instant;

public record MessageData(long id, long conversationId, long senderAccountId, String content, Instant sentAt) {

	/** Nội dung chat là riêng tư, không để lọt vào log. */
	@Override
	public String toString() {
		return "MessageData[id=%d, conversationId=%d]".formatted(id, conversationId);
	}

}

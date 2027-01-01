package vosor.server.negotiate;

/** Một tin nhắn vừa được lưu (UC23); dùng để đẩy tới hai thành viên đang nghe hội thoại. */
public record MessageSentEvent(long messageId, long conversationId) {
}

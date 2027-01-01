package vosor.server.negotiate;

import org.jspecify.annotations.Nullable;

/**
 * Hội thoại vừa chuyển từ đã đọc hết sang có tin chưa đọc với người nhận; dùng để tạo thông báo {@code NEW_MESSAGE}. Các
 * tin tiếp theo khi người nhận chưa đọc không phát sự kiện này (quyết định D-21).
 *
 * @param messageId tin chưa đọc đầu tiên
 * @param negotiateId {@code null} nếu là kênh Standard
 */
public record ConversationUnreadEvent(long messageId, long conversationId, @Nullable Long negotiateId,
		long senderAccountId, long recipientAccountId) {
}

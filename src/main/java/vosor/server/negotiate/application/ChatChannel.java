package vosor.server.negotiate.application;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.NegotiateStatus;

/**
 * Một cuộc hội thoại, nhìn từ một thành viên.
 *
 * @param unreadCount số tin của đối tác mà thành viên này chưa đọc
 * @param negotiate {@code null} nếu là kênh Standard
 */
public record ChatChannel(long conversationId, long partnerAccountId, @Nullable Instant lastMessageAt,
		long unreadCount, @Nullable NegotiateSummary negotiate) {

	public record NegotiateSummary(long id, long proposalId, NegotiateStatus status) {
	}

}

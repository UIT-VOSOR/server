package vosor.server.marketplace;

/** Vừa có yêu cầu Apply/Interest mới, kể cả khi gửi lại; dùng để tạo thông báo {@code NEW_REQUEST} cho bên nhận. */
public record RequestSentEvent(long requestId, RequestDirection direction, long proposalId, long senderAccountId,
		long recipientAccountId) {
}

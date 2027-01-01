package vosor.server.marketplace;

/** Vừa ghép đôi và mở Negotiate (BR20); dùng để tạo thông báo {@code NEGOTIATE_MATCHED} cho hai bên. */
public record RequestsMatchedEvent(long negotiateId, long proposalId, long volunteerAccountId,
		long sponsorAccountId) {
}

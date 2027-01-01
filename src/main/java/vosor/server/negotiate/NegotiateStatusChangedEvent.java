package vosor.server.negotiate;

/** Negotiate vừa đổi trạng thái. Lúc mở Negotiate dùng {@code RequestsMatchedEvent} của marketplace. */
public record NegotiateStatusChangedEvent(long negotiateId, long proposalId, NegotiateStatus previous,
		NegotiateStatus current) {
}

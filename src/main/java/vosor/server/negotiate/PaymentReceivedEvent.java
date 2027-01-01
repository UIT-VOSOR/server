package vosor.server.negotiate;

/**
 * Cổng thanh toán xác nhận đã nhận tiền cho một khoản hiện kim (UC30).
 *
 * @param duplicate khoản đã được nhận từ trước, tức là bị trả hai lần
 */
public record PaymentReceivedEvent(long paymentOrderId, long negotiateId, long proposalId, long volunteerAccountId,
		long sponsorAccountId, boolean duplicate) {
}

package vosor.server.negotiate.adapter.in.web;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.application.ChecklistItem.PaymentStatus;
import vosor.server.negotiate.application.PaymentOrder;

record PaymentOrderResponse(
		long id,
		@Schema(description = "VNĐ") BigDecimal amount,
		@Schema(description = "PENDING: chờ quét mã; PAID: đơn trước đó hóa ra đã trả") PaymentStatus status,
		@Schema(description = "Nội dung để sinh mã QR") @Nullable String orderUrl,
		Instant expiresAt,
		@Nullable Instant paidAt) {

	static PaymentOrderResponse of(PaymentOrder order) {
		return new PaymentOrderResponse(order.id(), order.amount(), order.status(), order.url(), order.expiresAt(),
				order.paidAt());
	}

}

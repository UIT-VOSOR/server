package vosor.server.negotiate.application;

import java.math.BigDecimal;
import java.time.Instant;

import org.jspecify.annotations.Nullable;

/**
 * Một mục checklist tài trợ.
 *
 * @param amount VNĐ, chỉ có với {@link Type#CASH}
 * @param received khoản hiện kim đã thanh toán hoặc hiện vật đã nhận
 * @param payment đơn thanh toán mới nhất của khoản hiện kim; {@code null} nếu chưa có đơn
 */
public record ChecklistItem(long id, long negotiateId, Type type, String description, @Nullable BigDecimal amount,
		@Nullable Integer quantity, @Nullable String unit, boolean received, @Nullable Instant receivedAt,
		@Nullable Payment payment) {

	public enum Type {

		CASH,

		IN_KIND

	}

	public record Payment(PaymentStatus status, @Nullable Instant paidAt) {
	}

	/** Khớp enum {@code payment_order_status} trong CSDL. */
	public enum PaymentStatus {

		PENDING,

		PAID,

		EXPIRED,

		FAILED

	}

}

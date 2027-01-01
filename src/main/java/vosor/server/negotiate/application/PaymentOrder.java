package vosor.server.negotiate.application;

import java.math.BigDecimal;
import java.time.Instant;

import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.application.ChecklistItem.PaymentStatus;

/**
 * Một lần trả khoản hiện kim (BR08).
 *
 * @param checklistItemId {@code null} nếu khoản đã bị xóa sau khi đơn hỏng
 * @param code mã đơn gửi cổng thanh toán
 * @param url dùng để sinh mã QR; {@code null} khi cổng chưa nhận đơn
 */
public record PaymentOrder(long id, long negotiateId, @Nullable Long checklistItemId, BigDecimal amount,
		PaymentStatus status, String code, @Nullable String url, Instant expiresAt, @Nullable Instant paidAt) {
}

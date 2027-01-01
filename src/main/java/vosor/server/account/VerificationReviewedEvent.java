package vosor.server.account;

import org.jspecify.annotations.Nullable;

/**
 * Quản trị viên vừa duyệt yêu cầu xác minh (UC39); dùng để tạo thông báo {@code VERIFICATION_RESULT} và gửi email
 * kết quả cho tổ chức.
 *
 * @param status {@code ACCEPTED} hoặc {@code DENIED}
 * @param denyReason lý do từ chối; {@code null} nếu được chấp nhận
 */
public record VerificationReviewedEvent(long requestId, long accountId, VerificationStatus status,
		@Nullable String denyReason) {
}

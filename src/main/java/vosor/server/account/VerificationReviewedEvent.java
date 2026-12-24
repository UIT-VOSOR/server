package vosor.server.account;

/**
 * Quản trị viên vừa duyệt yêu cầu xác minh (UC39); dùng để tạo thông báo {@code VERIFICATION_RESULT} cho tổ chức.
 *
 * @param status {@code ACCEPTED} hoặc {@code DENIED}
 */
public record VerificationReviewedEvent(long requestId, long accountId, VerificationStatus status) {
}

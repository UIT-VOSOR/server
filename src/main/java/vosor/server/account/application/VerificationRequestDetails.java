package vosor.server.account.application;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import vosor.server.account.VerificationStatus;

/**
 * @param message nội dung tổ chức gửi kèm
 * @param denyReason chỉ có khi bị từ chối
 */
public record VerificationRequestDetails(long id, long accountId, String email, @Nullable String message,
		VerificationStatus status, @Nullable String denyReason, Instant createdAt, @Nullable Instant reviewedAt) {
}

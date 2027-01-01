package vosor.server.account;

import org.jspecify.annotations.Nullable;

/**
 * Tổ chức vừa bị cảnh cáo (UC37, UC38, UC44, UC63); dùng để tạo thông báo {@code WARNING}, hoặc
 * {@code VERIFICATION_REVOKED} khi {@code reason} là {@link WarningReason#VERIFICATION_REVOKED}.
 *
 * @param referenceId id báo cáo, bài đăng hoặc phiên Present tùy {@code reason}
 * @param message lời cảnh cáo
 */
public record AccountWarnedEvent(long warningId, long accountId, WarningReason reason, @Nullable Long referenceId,
		String message) {
}

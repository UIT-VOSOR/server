package vosor.server.marketplace.application;

import org.jspecify.annotations.Nullable;

import vosor.server.marketplace.RequestDirection;

/**
 * Kết quả gửi yêu cầu.
 *
 * @param negotiateId Negotiate vừa mở nếu ghép đôi được, ngược lại là {@code null}
 */
public record SentRequest(long requestId, RequestDirection direction, @Nullable Long negotiateId) {
}

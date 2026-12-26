package vosor.server.negotiate;

import java.util.UUID;

/**
 * Một bên vừa đổi lựa chọn (UC42-BR2); dùng để tạo thông báo {@code PARTNER_DECISION} cho đối tác.
 *
 * @param changeId riêng cho mỗi lần đổi, vì một bên có thể chọn rồi bỏ chọn nhiều lần
 */
public record NegotiateDecisionChangedEvent(UUID changeId, long negotiateId, long proposalId, long partnerAccountId,
		NegotiateDecision previous, NegotiateDecision current) {
}

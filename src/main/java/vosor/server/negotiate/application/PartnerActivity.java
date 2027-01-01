package vosor.server.negotiate.application;

import java.time.Instant;

/** Đối tác trong danh sách chat và lần hoạt động gần nhất trên mọi hội thoại với họ. */
public record PartnerActivity(long partnerAccountId, Instant lastActivityAt) {
}

package vosor.server.account;

/** Tổ chức chưa xác thực email vừa yêu cầu gửi lại link xác thực (UC01-BR9). */
public record VerificationLinkRequestedEvent(long accountId) {
}

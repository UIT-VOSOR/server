package vosor.server.account;

/** Tổ chức vừa yêu cầu link đặt lại mật khẩu (UC03). */
public record PasswordResetRequestedEvent(long accountId) {
}

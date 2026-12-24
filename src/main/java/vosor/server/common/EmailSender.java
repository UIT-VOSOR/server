package vosor.server.common;

/**
 * Gửi email hệ thống (C-INT-05). Chỉ gọi từ listener bất đồng bộ, không gọi trong giao dịch nghiệp vụ:
 *
 * <pre>{@code
 * @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
 * void on(AccountRegisteredEvent event) {
 *     String token = authTokens.issue(event.accountId(), AuthTokenPurpose.EMAIL_VERIFICATION);
 *     emails.send(new EmailMessage.EmailVerification(emailOf(event.accountId()), token));
 * }
 * }</pre>
 *
 * <p>{@code NOT_SUPPORTED} để không giữ kết nối CSDL trong lúc chờ máy chủ email. Token tạo ngay trong listener, không
 * đặt trong sự kiện, vì sự kiện được lưu nguyên văn ở {@code event_publication}.
 *
 * <p>Gửi lỗi thì ném exception; cứ để lan ra khỏi listener, sự kiện sẽ được phát lại có giới hạn
 * ({@code vosor.events.retry}).
 */
public interface EmailSender {

	/** @throws IllegalStateException nếu đang trong giao dịch CSDL */
	void send(EmailMessage message);

}

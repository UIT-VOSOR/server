package vosor.server.account.application;

import org.springframework.stereotype.Service;

import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.domain.AuthTokenPurpose;
import vosor.server.common.EmailMessage;
import vosor.server.common.EmailSender;

/**
 * Gửi email kèm link dùng một lần. Gọi ngoài giao dịch. Mỗi lần gửi (kể cả gửi lại sau lỗi) tạo một token mới; bỏ qua
 * nếu tài khoản không còn tồn tại.
 */
@Service
public class AccountEmailService {

	private final AccountRepository accounts;

	private final AuthTokenService tokens;

	private final EmailSender emails;

	AccountEmailService(AccountRepository accounts, AuthTokenService tokens, EmailSender emails) {
		this.accounts = accounts;
		this.tokens = tokens;
		this.emails = emails;
	}

	/** Thời hạn link tính từ lúc dịch vụ email nhận thư; gửi lỗi thì tính từ lúc tạo link (UC01-BR3). */
	public void sendVerificationLink(long accountId) {
		accounts.findEmail(accountId).filter(email -> !email.verified()).ifPresent(email -> {
			String token = tokens.issue(accountId, AuthTokenPurpose.EMAIL_VERIFICATION);
			emails.send(new EmailMessage.EmailVerification(email.address(), token));
			tokens.restartLifetime(token, AuthTokenPurpose.EMAIL_VERIFICATION);
		});
	}

	public void sendPasswordResetLink(long accountId) {
		accounts.findEmail(accountId)
				.ifPresent(email -> emails.send(new EmailMessage.PasswordReset(email.address(),
						tokens.issue(accountId, AuthTokenPurpose.PASSWORD_RESET))));
	}

}

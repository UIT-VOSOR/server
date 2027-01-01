package vosor.server.account.application;

import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import vosor.server.account.VerificationStatus;
import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.application.port.OrganizationRepository;
import vosor.server.account.domain.AuthTokenPurpose;
import vosor.server.common.EmailMessage;
import vosor.server.common.EmailSender;

/**
 * Gửi email của tài khoản: link dùng một lần, kết quả xác minh. Gọi ngoài giao dịch. Mỗi lần gửi link (kể cả gửi lại
 * sau lỗi) tạo một token mới; bỏ qua nếu tài khoản không còn tồn tại.
 */
@Service
public class AccountEmailService {

	private final AccountRepository accounts;

	private final OrganizationRepository organizations;

	private final AuthTokenService tokens;

	private final EmailSender emails;

	AccountEmailService(AccountRepository accounts, OrganizationRepository organizations, AuthTokenService tokens,
			EmailSender emails) {
		this.accounts = accounts;
		this.organizations = organizations;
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

	/** Kết quả duyệt xác minh (UC39-BR5, BR39). */
	public void sendVerificationResult(long accountId, VerificationStatus status, @Nullable String denyReason) {
		accounts.findEmail(accountId).ifPresent(email -> {
			String name = organizations.findByAccountIds(List.of(accountId)).getFirst().name();
			emails.send(status == VerificationStatus.ACCEPTED
					? new EmailMessage.VerificationAccepted(email.address(), name)
					: new EmailMessage.VerificationDenied(email.address(), name, Objects.requireNonNull(denyReason)));
		});
	}

}

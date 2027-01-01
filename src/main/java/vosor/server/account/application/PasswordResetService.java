package vosor.server.account.application;

import java.time.Instant;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.account.PasswordResetRequestedEvent;
import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.application.port.CredentialRepository;
import vosor.server.account.application.port.PasswordHasher;
import vosor.server.account.domain.AuthTokenPurpose;
import vosor.server.account.domain.EmailAddress;
import vosor.server.common.BusinessException;
import vosor.server.common.RateLimit;
import vosor.server.common.RateLimiter;
import vosor.server.common.SessionRealm;

/** Quên mật khẩu (UC03), chỉ dành cho tài khoản tổ chức. */
@Service
public class PasswordResetService {

	private final AccountRepository accounts;

	private final CredentialRepository credentials;

	private final PasswordHasher passwordHasher;

	private final AuthTokenService tokens;

	private final SessionService sessions;

	private final LoginThrottle throttle;

	private final RateLimiter rateLimiter;

	private final ApplicationEventPublisher events;

	private final TransactionTemplate transactions;

	PasswordResetService(AccountRepository accounts, CredentialRepository credentials, PasswordHasher passwordHasher,
			AuthTokenService tokens, SessionService sessions, LoginThrottle throttle, RateLimiter rateLimiter,
			ApplicationEventPublisher events, TransactionTemplate transactions) {
		this.accounts = accounts;
		this.credentials = credentials;
		this.passwordHasher = passwordHasher;
		this.tokens = tokens;
		this.sessions = sessions;
		this.throttle = throttle;
		this.rateLimiter = rateLimiter;
		this.events = events;
		this.transactions = transactions;
	}

	/** Yêu cầu gửi link. SRS yêu cầu báo rõ khi email chưa đăng ký (UC03-BR1). */
	@Transactional
	public void requestLink(String rawEmail) {
		String email = EmailAddress.normalize(rawEmail);
		rateLimiter.acquire(RateLimit.PASSWORD_RESET, email);
		// MSG 12
		long accountId = credentials.findAccount(email)
				.orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "EMAIL_NOT_REGISTERED",
						"Email chưa được đăng ký trong hệ thống."))
				.id();
		events.publishEvent(new PasswordResetRequestedEvent(accountId));
	}

	/** Kiểm tra link khi người dùng vừa mở, trước khi nhập mật khẩu mới (UC03-BR3); link vẫn dùng được sau đó. */
	@Transactional(readOnly = true)
	public void checkLink(String token) {
		if (!tokens.isUsable(token, AuthTokenPurpose.PASSWORD_RESET)) {
			throw invalidLink();
		}
	}

	/** Đổi mật khẩu và đăng xuất khỏi mọi thiết bị. */
	public void reset(String token, String newPassword) {
		PasswordRules.check(newPassword);
		String passwordHash = passwordHasher.hash(newPassword);
		String email = transactions.execute(status -> {
			long accountId = tokens.consume(token, AuthTokenPurpose.PASSWORD_RESET)
					.orElseThrow(PasswordResetService::invalidLink);
			accounts.changePassword(accountId, passwordHash, Instant.now());
			sessions.closeAllOfAccount(accountId);
			return accounts.findEmail(accountId).orElseThrow().address();
		});
		// Người dùng phải đăng nhập được ngay bằng mật khẩu mới, kể cả khi vừa bị khóa tạm do nhập sai nhiều lần
		throttle.succeed(SessionRealm.ORGANIZATION, email);
	}

	/** MSG 15. */
	private static BusinessException invalidLink() {
		return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_RESET_LINK",
				"Link đặt lại mật khẩu không hợp lệ hoặc đã hết hạn.");
	}

}

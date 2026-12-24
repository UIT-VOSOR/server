package vosor.server.account.application;

import java.time.Duration;
import java.time.Instant;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.account.AccountRegisteredEvent;
import vosor.server.account.VerificationLinkRequestedEvent;
import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.application.port.CredentialRepository;
import vosor.server.account.application.port.CredentialRepository.AccountCredential;
import vosor.server.account.application.port.PasswordHasher;
import vosor.server.account.domain.AccountType;
import vosor.server.account.domain.AuthTokenPurpose;
import vosor.server.account.domain.EmailAddress;
import vosor.server.common.BusinessException;
import vosor.server.common.RateLimit;
import vosor.server.common.RateLimitExceededException;
import vosor.server.common.RateLimiter;

/**
 * Đăng ký và xác thực email (UC01).
 *
 * <p>Không xác thực trước khi link mới nhất hết hạn thì tài khoản bị xóa, để email đăng ký lại được (UC01-BR1, BR8). Việc xóa diễn ra khi có người đăng ký lại email đó, và định kỳ cho phần còn lại.
 */
@Service
public class RegistrationService {

	private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

	private final AccountRepository accounts;

	private final CredentialRepository credentials;

	private final PasswordHasher passwordHasher;

	private final AuthTokenService tokens;

	private final RateLimiter rateLimiter;

	private final ApplicationEventPublisher events;

	private final TransactionTemplate transactions;

	RegistrationService(AccountRepository accounts, CredentialRepository credentials, PasswordHasher passwordHasher,
			AuthTokenService tokens, RateLimiter rateLimiter, ApplicationEventPublisher events,
			TransactionTemplate transactions) {
		this.accounts = accounts;
		this.credentials = credentials;
		this.passwordHasher = passwordHasher;
		this.tokens = tokens;
		this.rateLimiter = rateLimiter;
		this.events = events;
		this.transactions = transactions;
	}

	public void registerVolunteer(String email, String password, String organizationName) {
		register(AccountType.VOLUNTEER, email, password, organizationName);
	}

	public void registerSponsor(String email, String password, String companyName) {
		register(AccountType.SPONSOR, email, password, companyName);
	}

	/** Dùng link xác thực. Không tự đăng nhập. */
	@Transactional
	public void verifyEmail(String token) {
		// MSG 8
		long accountId = tokens.consume(token, AuthTokenPurpose.EMAIL_VERIFICATION)
				.orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_VERIFICATION_LINK",
						"Link xác thực không hợp lệ hoặc đã hết hạn."));
		accounts.markEmailVerified(accountId, Instant.now());
	}

	/** Gửi lại link xác thực (UC01-BR9). Link cũ bị vô hiệu khi link mới được tạo. */
	@Transactional
	public void resendVerificationLink(String rawEmail) {
		String email = EmailAddress.normalize(rawEmail);
		// MSG 12
		AccountCredential account = credentials.findAccount(email)
				.orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "EMAIL_NOT_REGISTERED",
						"Email chưa được đăng ký trong hệ thống."));
		if (account.emailVerified()) {
			// MSG 47
			throw new BusinessException(HttpStatus.CONFLICT, "EMAIL_ALREADY_VERIFIED",
					"Email đã được xác thực. Vui lòng đăng nhập.");
		}
		acquireResend(email, account.registeredAt());
		events.publishEvent(new VerificationLinkRequestedEvent(account.id()));
	}

	/** Xóa các tài khoản để quá hạn link mà chưa xác thực email. */
	@Transactional
	public void discardExpired() {
		discardExpired(null);
	}

	private void register(AccountType type, String rawEmail, String password, String organizationName) {
		PasswordRules.check(password);
		String email = EmailAddress.normalize(rawEmail);
		// Băm ngoài giao dịch để không giữ kết nối CSDL trong lúc đó
		String passwordHash = passwordHasher.hash(password);
		try {
			transactions.executeWithoutResult(status -> {
				discardExpired(email);
				if (credentials.findAccount(email).isPresent()) {
					throw emailTaken();
				}
				long accountId = accounts.create(email, passwordHash, type, organizationName.strip(), Instant.now());
				events.publishEvent(new AccountRegisteredEvent(accountId));
			});
		}
		catch (DataIntegrityViolationException ex) {
			if (String.valueOf(ex.getMessage()).contains("accounts_email_key")) {
				throw emailTaken();
			}
			throw ex;
		}
	}

	/** Lần gửi khi đăng ký cũng tính vào khoảng cách tối thiểu, nhưng không tính vào số lần gửi lại mỗi giờ. */
	private void acquireResend(String email, Instant registeredAt) {
		Duration sinceRegistration = Duration.between(registeredAt, Instant.now());
		Duration interval = RateLimit.VERIFICATION_RESEND_INTERVAL.window();
		if (sinceRegistration.compareTo(interval) < 0) {
			throw resendLimited(interval.minus(sinceRegistration));
		}
		try {
			rateLimiter.acquire(RateLimit.VERIFICATION_RESEND_INTERVAL, email);
			rateLimiter.acquire(RateLimit.VERIFICATION_RESEND, email);
		}
		catch (RateLimitExceededException ex) {
			throw resendLimited(ex.getRetryAfter());
		}
	}

	private void discardExpired(@Nullable String email) {
		Instant now = Instant.now();
		int deleted = accounts.deleteExpiredRegistrations(email,
				now.minus(AuthTokenPurpose.EMAIL_VERIFICATION.timeToLive()), now);
		if (deleted > 0) {
			log.atInfo().addKeyValue("event", "registration_expired").addKeyValue("count", deleted)
					.log("Đã xóa {} tài khoản không xác thực email trong thời hạn", deleted);
		}
	}

	/** MSG 46. */
	private static RateLimitExceededException resendLimited(Duration retryAfter) {
		return new RateLimitExceededException(retryAfter,
				"Bạn đã yêu cầu gửi lại quá nhiều lần. Vui lòng thử lại sau.");
	}

	/** MSG 5. */
	private static BusinessException emailTaken() {
		return new BusinessException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email đã được đăng ký.");
	}

}

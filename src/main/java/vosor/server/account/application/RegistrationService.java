package vosor.server.account.application;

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
import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.application.port.CredentialRepository;
import vosor.server.account.application.port.PasswordHasher;
import vosor.server.account.domain.AccountType;
import vosor.server.account.domain.AuthTokenPurpose;
import vosor.server.account.domain.EmailAddress;
import vosor.server.common.BusinessException;

/**
 * Đăng ký và xác thực email (UC01).
 *
 * <p>Đăng ký mà không xác thực trước khi link hết hạn thì tài khoản bị xóa, để email đăng ký lại được (quyết định
 * 24/12/2026, #24). Việc xóa diễn ra khi có người đăng ký lại email đó, và định kỳ cho phần còn lại.
 */
@Service
public class RegistrationService {

	private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

	private final AccountRepository accounts;

	private final CredentialRepository credentials;

	private final PasswordHasher passwordHasher;

	private final AuthTokenService tokens;

	private final ApplicationEventPublisher events;

	private final TransactionTemplate transactions;

	RegistrationService(AccountRepository accounts, CredentialRepository credentials, PasswordHasher passwordHasher,
			AuthTokenService tokens, ApplicationEventPublisher events, TransactionTemplate transactions) {
		this.accounts = accounts;
		this.credentials = credentials;
		this.passwordHasher = passwordHasher;
		this.tokens = tokens;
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

	private void discardExpired(@Nullable String email) {
		Instant now = Instant.now();
		int deleted = accounts.deleteExpiredRegistrations(email,
				now.minus(AuthTokenPurpose.EMAIL_VERIFICATION.timeToLive()), now);
		if (deleted > 0) {
			log.atInfo().addKeyValue("event", "registration_expired").addKeyValue("count", deleted)
					.log("Đã xóa {} tài khoản không xác thực email trong thời hạn", deleted);
		}
	}

	/** MSG 5. */
	private static BusinessException emailTaken() {
		return new BusinessException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email đã được đăng ký.");
	}

}

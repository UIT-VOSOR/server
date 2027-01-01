package vosor.server.account.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import vosor.server.account.application.port.CredentialRepository;
import vosor.server.account.application.port.CredentialRepository.AccountCredential;
import vosor.server.account.application.port.CredentialRepository.AdminCredential;
import vosor.server.account.application.port.PasswordHasher;
import vosor.server.account.domain.EmailAddress;
import vosor.server.common.BusinessException;
import vosor.server.common.SessionRealm;

/**
 * Đăng nhập (UC02), tách riêng tổ chức và Quản trị viên (C-SCO-03).
 *
 * <p>Không mở giao dịch quanh cả use case: băm mật khẩu tốn thời gian, không nên giữ kết nối CSDL trong lúc đó.
 */
@Service
public class LoginService {

	private static final Logger log = LoggerFactory.getLogger(LoginService.class);

	private final CredentialRepository credentials;

	private final PasswordHasher passwordHasher;

	private final LoginThrottle throttle;

	private final SessionService sessions;

	/** So với bản băm này khi email không tồn tại, để thời gian phản hồi không lộ email nào có tài khoản. */
	private final String unknownEmailHash;

	LoginService(CredentialRepository credentials, PasswordHasher passwordHasher, LoginThrottle throttle,
			SessionService sessions) {
		this.credentials = credentials;
		this.passwordHasher = passwordHasher;
		this.throttle = throttle;
		this.sessions = sessions;
		this.unknownEmailHash = passwordHasher.hash(UUID.randomUUID().toString());
	}

	/** Tài khoản bị chặn vẫn đăng nhập được nhưng chỉ có quyền như Khách (UC02-BR4). */
	public IssuedSession loginOrganization(String email, String password) {
		AccountCredential account = verify(SessionRealm.ORGANIZATION, email, password, credentials::findAccount,
				AccountCredential::passwordHash);
		if (!account.emailVerified()) {
			logOutcome(SessionRealm.ORGANIZATION, "email_not_verified", account.id());
			// MSG 10
			throw new BusinessException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
					"Tài khoản chưa xác thực email. Vui lòng kiểm tra email và nhấn link xác thực.");
		}
		IssuedSession session = sessions.openForAccount(account.id());
		logOutcome(SessionRealm.ORGANIZATION, "success", account.id());
		return session;
	}

	public IssuedSession loginAdmin(String email, String password) {
		AdminCredential admin = verify(SessionRealm.ADMIN, email, password, credentials::findAdmin,
				AdminCredential::passwordHash);
		IssuedSession session = sessions.openForAdmin(admin.id());
		logOutcome(SessionRealm.ADMIN, "success", admin.id());
		return session;
	}

	private <T> T verify(SessionRealm realm, String rawEmail, String password, Function<String, Optional<T>> finder,
			Function<T, String> passwordHash) {
		String email = EmailAddress.normalize(rawEmail);
		if (!throttle.tryBegin(realm, email, Instant.now())) {
			logFailure(realm, "locked", email);
			throw locked();
		}
		Optional<T> credential = finder.apply(email);
		boolean matches = passwordHasher.matches(password, credential.map(passwordHash).orElse(unknownEmailHash));
		if (credential.isEmpty() || !matches) {
			boolean lockedNow = throttle.fail(realm, email, Instant.now());
			logFailure(realm, lockedNow ? "locked" : "invalid_credentials", email);
			throw lockedNow ? locked() : invalidCredentials();
		}
		throttle.succeed(realm, email);
		return credential.get();
	}

	private static void logOutcome(SessionRealm realm, String outcome, long userId) {
		log.atInfo().addKeyValue("event", "login").addKeyValue("realm", realm).addKeyValue("outcome", outcome)
				.addKeyValue("user_id", userId).log("Đăng nhập {} {}: {}", realm, userId, outcome);
	}

	/** Email được che, vì người dùng có thể gõ nhầm mật khẩu vào ô email. */
	private static void logFailure(SessionRealm realm, String outcome, String email) {
		String masked = EmailAddress.mask(email);
		log.atWarn().addKeyValue("event", "login").addKeyValue("realm", realm).addKeyValue("outcome", outcome)
				.addKeyValue("email", masked).log("Đăng nhập {} {}: {}", realm, masked, outcome);
	}

	/** MSG 9. */
	private static BusinessException invalidCredentials() {
		return new BusinessException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng.");
	}

	/** MSG 44. */
	private static BusinessException locked() {
		return new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "LOGIN_LOCKED",
				"Bạn đã nhập sai mật khẩu quá nhiều lần. Vui lòng thử lại sau 15 phút.");
	}

}

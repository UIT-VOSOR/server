package vosor.server.account.application;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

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
			// MSG 10
			throw new BusinessException(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED",
					"Tài khoản chưa xác thực email. Vui lòng kiểm tra email và nhấn link xác thực.");
		}
		return sessions.openForAccount(account.id());
	}

	public IssuedSession loginAdmin(String email, String password) {
		AdminCredential admin = verify(SessionRealm.ADMIN, email, password, credentials::findAdmin,
				AdminCredential::passwordHash);
		return sessions.openForAdmin(admin.id());
	}

	private <T> T verify(SessionRealm realm, String rawEmail, String password, Function<String, Optional<T>> finder,
			Function<T, String> passwordHash) {
		String email = EmailAddress.normalize(rawEmail);
		if (!throttle.tryBegin(realm, email, Instant.now())) {
			throw locked();
		}
		Optional<T> credential = finder.apply(email);
		boolean matches = passwordHasher.matches(password, credential.map(passwordHash).orElse(unknownEmailHash));
		if (credential.isEmpty() || !matches) {
			throw throttle.fail(realm, email, Instant.now()) ? locked() : invalidCredentials();
		}
		throttle.succeed(realm, email);
		return credential.get();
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

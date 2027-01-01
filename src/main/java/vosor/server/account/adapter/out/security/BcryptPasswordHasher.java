package vosor.server.account.adapter.out.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import vosor.server.account.application.port.PasswordHasher;

/** bcrypt, salt ngẫu nhiên nằm trong bản băm. */
@Component
class BcryptPasswordHasher implements PasswordHasher {

	private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

	@Override
	public String hash(String password) {
		return encoder.encode(password);
	}

	@Override
	public boolean matches(String password, String passwordHash) {
		return encoder.matches(password, passwordHash);
	}

}

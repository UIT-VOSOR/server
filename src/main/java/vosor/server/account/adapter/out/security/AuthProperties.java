package vosor.server.account.adapter.out.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình {@code vosor.auth.*}.
 *
 * @param tokenSecret khóa ký token phiên, ít nhất 32 byte
 */
@ConfigurationProperties("vosor.auth")
record AuthProperties(String tokenSecret) {

	/** Không để khóa lọt vào log. */
	@Override
	public String toString() {
		return "AuthProperties[]";
	}

}

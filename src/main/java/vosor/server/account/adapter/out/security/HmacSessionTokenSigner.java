package vosor.server.account.adapter.out.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.OptionalLong;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import vosor.server.account.application.port.SessionTokenSigner;

/**
 * Token dạng {@code <id phiên>.<hết hạn, epoch giây>.<HMAC-SHA256 base64url>}. Client coi token là chuỗi mờ; vai trò và
 * trạng thái không nằm trong token mà đọc từ CSDL theo phiên.
 */
@Component
@EnableConfigurationProperties(AuthProperties.class)
class HmacSessionTokenSigner implements SessionTokenSigner {

	private static final String ALGORITHM = "HmacSHA256";

	private static final int MIN_SECRET_BYTES = 32;

	private final SecretKeySpec key;

	HmacSessionTokenSigner(AuthProperties properties) {
		String secret = properties.tokenSecret();
		byte[] bytes = secret != null ? secret.getBytes(StandardCharsets.UTF_8) : new byte[0];
		if (bytes.length < MIN_SECRET_BYTES) {
			throw new IllegalStateException(
					"vosor.auth.token-secret (AUTH_TOKEN_SECRET) phải dài ít nhất %d byte".formatted(MIN_SECRET_BYTES));
		}
		this.key = new SecretKeySpec(bytes, ALGORITHM);
	}

	@Override
	public String sign(long sessionId, Instant expiresAt) {
		String payload = sessionId + "." + expiresAt.getEpochSecond();
		return payload + "." + signature(payload);
	}

	@Override
	public OptionalLong verify(String token, Instant now) {
		int signatureStart = token.lastIndexOf('.');
		if (signatureStart < 0) {
			return OptionalLong.empty();
		}
		String payload = token.substring(0, signatureStart);
		byte[] actual = token.substring(signatureStart + 1).getBytes(StandardCharsets.UTF_8);
		if (!MessageDigest.isEqual(signature(payload).getBytes(StandardCharsets.UTF_8), actual)) {
			return OptionalLong.empty();
		}
		// Chữ ký đúng nên payload chắc chắn do sign() tạo ra
		int separator = payload.indexOf('.');
		long expiresAt = Long.parseLong(payload.substring(separator + 1));
		return now.getEpochSecond() < expiresAt ? OptionalLong.of(Long.parseLong(payload.substring(0, separator)))
				: OptionalLong.empty();
	}

	private String signature(String payload) {
		try {
			Mac mac = Mac.getInstance(ALGORITHM);
			mac.init(key);
			return Base64.getUrlEncoder().withoutPadding()
					.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

}

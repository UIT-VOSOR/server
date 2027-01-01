package vosor.server.account.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.application.port.AuthTokenRepository;
import vosor.server.account.domain.AuthTokenPurpose;

/**
 * Token dùng một lần trong link xác thực email (UC01) và đặt lại mật khẩu (UC03). CSDL chỉ lưu bản băm.
 *
 * <p>Băm bằng SHA-256 không salt là đủ vì token ngẫu nhiên 256-bit, và cần tra cứu trực tiếp theo bản băm.
 */
@Service
public class AuthTokenService {

	private static final int TOKEN_BYTES = 32;

	private final SecureRandom random = new SecureRandom();

	private final AuthTokenRepository tokens;

	AuthTokenService(AuthTokenRepository tokens) {
		this.tokens = tokens;
	}

	/**
	 * Tạo token và trả về giá trị gốc để đưa vào link; không ghi giá trị này vào log hay CSDL. Các token cũ cùng mục đích
	 * của tài khoản bị vô hiệu.
	 */
	@Transactional
	public String issue(long accountId, AuthTokenPurpose purpose) {
		byte[] bytes = new byte[TOKEN_BYTES];
		random.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		Instant now = Instant.now();
		tokens.replace(accountId, purpose, hash(token), now, now.plus(purpose.timeToLive()));
		return token;
	}

	/** Tính lại thời hạn từ thời điểm hiện tại; token đã dùng hoặc đã bị vô hiệu thì giữ nguyên. */
	@Transactional
	public void restartLifetime(String token, AuthTokenPurpose purpose) {
		tokens.changeExpiry(hash(token), Instant.now().plus(purpose.timeToLive()));
	}

	/**
	 * Dùng token. Gọi trong cùng giao dịch với thao tác mà token cho phép, để thao tác lỗi thì token vẫn dùng lại được.
	 *
	 * @return id tài khoản, hoặc rỗng nếu token không hợp lệ, đã dùng hay hết hạn
	 */
	@Transactional
	public Optional<Long> consume(String token, AuthTokenPurpose purpose) {
		return tokens.consume(hash(token), purpose, Instant.now());
	}

	/** Token còn dùng được hay không; token vẫn giữ nguyên hiệu lực. */
	@Transactional(readOnly = true)
	public boolean isUsable(String token, AuthTokenPurpose purpose) {
		return tokens.isUsable(hash(token), purpose, Instant.now());
	}

	private static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}

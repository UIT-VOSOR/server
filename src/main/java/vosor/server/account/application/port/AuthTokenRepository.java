package vosor.server.account.application.port;

import java.time.Instant;
import java.util.Optional;

import vosor.server.account.domain.AuthTokenPurpose;

public interface AuthTokenRepository {

	/** Vô hiệu các token chưa dùng cùng mục đích của tài khoản rồi tạo token mới, để chỉ link mới nhất dùng được. */
	void replace(long accountId, AuthTokenPurpose purpose, String tokenHash, Instant createdAt, Instant expiresAt);

	/** Đổi thời hạn của token; không làm gì nếu token đã dùng hoặc đã bị vô hiệu. */
	void changeExpiry(String tokenHash, Instant expiresAt);

	/**
	 * Đánh dấu token đã dùng trong một câu lệnh nguyên tử: hai request đồng thời thì chỉ một request thành công.
	 *
	 * @return id tài khoản, hoặc rỗng nếu token không tồn tại, sai mục đích, đã dùng hay hết hạn
	 */
	Optional<Long> consume(String tokenHash, AuthTokenPurpose purpose, Instant now);

	/** Token còn dùng được hay không; không đánh dấu đã dùng. */
	boolean isUsable(String tokenHash, AuthTokenPurpose purpose, Instant now);

}

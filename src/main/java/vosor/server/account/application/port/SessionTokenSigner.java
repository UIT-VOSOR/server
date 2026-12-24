package vosor.server.account.application.port;

import java.time.Instant;
import java.util.OptionalLong;

/** Token phiên ký số mang id của {@code login_sessions}. */
public interface SessionTokenSigner {

	String sign(long sessionId, Instant expiresAt);

	/** Id phiên trong token, hoặc rỗng nếu token sai định dạng, sai chữ ký hay hết hạn. */
	OptionalLong verify(String token, Instant now);

}

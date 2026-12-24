package vosor.server.common;

import java.util.Optional;

/** Đổi token phiên thành người dùng hiện hành. Module {@code account} cài đặt; chuỗi filter bảo mật gọi. */
public interface SessionAuthenticator {

	/**
	 * @return rỗng nếu token sai chữ ký, hết hạn, hoặc phiên đã bị thu hồi
	 */
	Optional<AuthenticatedUser> authenticate(String token);

}

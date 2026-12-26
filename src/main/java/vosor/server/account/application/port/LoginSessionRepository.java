package vosor.server.account.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import vosor.server.common.AuthenticatedUser;

public interface LoginSessionRepository {

	/** Trả về id của phiên. */
	long createForAccount(long accountId, Instant createdAt, Instant expiresAt);

	/** Trả về id của phiên. */
	long createForAdmin(long adminId, Instant createdAt, Instant expiresAt);

	/** Người dùng của phiên còn hạn, kèm trạng thái tài khoản tại thời điểm đọc. */
	Optional<AuthenticatedUser> findActiveUser(long sessionId, Instant now);

	void delete(long sessionId);

	/** @return id các phiên đã xóa */
	List<Long> deleteByAccount(long accountId);

	void deleteExpired(Instant now);

}

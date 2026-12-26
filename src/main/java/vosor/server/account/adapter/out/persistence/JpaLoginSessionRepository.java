package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Component;

import vosor.server.account.adapter.out.persistence.LoginSessionJpaRepository.SessionOwner;
import vosor.server.account.application.port.LoginSessionRepository;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.UserRole;

@Component
class JpaLoginSessionRepository implements LoginSessionRepository {

	private final LoginSessionJpaRepository sessions;

	JpaLoginSessionRepository(LoginSessionJpaRepository sessions) {
		this.sessions = sessions;
	}

	@Override
	public long createForAccount(long accountId, Instant createdAt, Instant expiresAt) {
		return sessions.save(new LoginSessionEntity(accountId, null, createdAt, expiresAt)).getId();
	}

	@Override
	public long createForAdmin(long adminId, Instant createdAt, Instant expiresAt) {
		return sessions.save(new LoginSessionEntity(null, adminId, createdAt, expiresAt)).getId();
	}

	@Override
	public Optional<AuthenticatedUser> findActiveUser(long sessionId, Instant now) {
		return sessions.findActiveOwner(sessionId, now).map(owner -> toUser(sessionId, owner));
	}

	@Override
	public void delete(long sessionId) {
		sessions.deleteBySessionId(sessionId);
	}

	@Override
	public List<Long> deleteByAccount(long accountId) {
		return sessions.deleteByAccountId(accountId);
	}

	@Override
	public void deleteExpired(Instant now) {
		sessions.deleteExpired(now);
	}

	private static AuthenticatedUser toUser(long sessionId, SessionOwner owner) {
		Long adminId = owner.getAdminId();
		if (adminId != null) {
			return new AuthenticatedUser(adminId, UserRole.ADMIN, null, false, sessionId);
		}
		UserRole role = switch (Objects.requireNonNull(owner.getAccountType())) {
			case VOLUNTEER -> UserRole.VOLUNTEER;
			case SPONSOR -> UserRole.SPONSOR;
		};
		return new AuthenticatedUser(Objects.requireNonNull(owner.getAccountId()), role, owner.getStatus(),
				Boolean.TRUE.equals(owner.getVerified()), sessionId);
	}

}

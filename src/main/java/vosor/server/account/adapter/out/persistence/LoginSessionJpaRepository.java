package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import vosor.server.account.domain.AccountType;
import vosor.server.common.AccountStatus;

interface LoginSessionJpaRepository extends Repository<LoginSessionEntity, Long> {

	LoginSessionEntity save(LoginSessionEntity session);

	@Query("""
			select s.accountId as accountId, s.adminId as adminId, a.accountType as accountType, a.status as status,
			    a.verified as verified
			from LoginSessionEntity s left join AccountEntity a on a.id = s.accountId
			where s.id = :sessionId and s.expiresAt > :now
			""")
	Optional<SessionOwner> findActiveOwner(long sessionId, Instant now);

	@Modifying
	@Query("delete from LoginSessionEntity s where s.id = :sessionId")
	void deleteBySessionId(long sessionId);

	@Query(value = "delete from login_sessions where account_id = :accountId returning id", nativeQuery = true)
	List<Long> deleteByAccountId(long accountId);

	@Modifying
	@Query("delete from LoginSessionEntity s where s.expiresAt <= :now")
	void deleteExpired(Instant now);

	interface SessionOwner {

		@Nullable Long getAccountId();

		@Nullable Long getAdminId();

		@Nullable AccountType getAccountType();

		@Nullable AccountStatus getStatus();

		@Nullable Boolean getVerified();

	}

}

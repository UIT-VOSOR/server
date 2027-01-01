package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import vosor.server.account.domain.AuthTokenPurpose;

interface AuthTokenJpaRepository extends Repository<AuthTokenEntity, Long> {

	AuthTokenEntity save(AuthTokenEntity token);

	boolean existsByTokenHashAndPurposeAndUsedAtIsNullAndExpiresAtAfter(String tokenHash, AuthTokenPurpose purpose,
			Instant now);

	@Modifying
	@Query("""
			update AuthTokenEntity t set t.usedAt = :now
			where t.tokenHash = :tokenHash and t.purpose = :purpose and t.usedAt is null and t.expiresAt > :now
			""")
	int markUsed(String tokenHash, AuthTokenPurpose purpose, Instant now);

	@Modifying
	@Query("""
			update AuthTokenEntity t set t.usedAt = :now
			where t.accountId = :accountId and t.purpose = :purpose and t.usedAt is null
			""")
	void invalidateUnused(long accountId, AuthTokenPurpose purpose, Instant now);

	@Modifying
	@Query("update AuthTokenEntity t set t.expiresAt = :expiresAt where t.tokenHash = :tokenHash and t.usedAt is null")
	void changeExpiry(String tokenHash, Instant expiresAt);

	@Query("select t.accountId from AuthTokenEntity t where t.tokenHash = :tokenHash")
	Long findAccountId(String tokenHash);

}

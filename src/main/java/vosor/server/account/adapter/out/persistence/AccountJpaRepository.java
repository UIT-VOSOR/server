package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface AccountJpaRepository extends Repository<AccountEntity, Long> {

	AccountEntity saveAndFlush(AccountEntity account);

	Optional<AccountEntity> findById(long id);

	Optional<AccountEntity> findByEmail(String email);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from AccountEntity a where a.id = :id")
	Optional<AccountEntity> lockById(long id);

	/** {@code skip locked}: tài khoản đang được giao dịch khác xử lý thì để lần sau. */
	@Query(nativeQuery = true, value = """
			select a.id from accounts a
			where a.email_verified_at is null
			  and a.created_at <= :registeredBefore
			  and (cast(:email as varchar) is null or a.email = cast(:email as varchar))
			  and not exists (select 1 from auth_tokens t
				  where t.account_id = a.id and t.purpose = 'EMAIL_VERIFICATION'
				  and t.used_at is null and t.expires_at > :now)
			  and not exists (select 1 from warnings w where w.account_id = a.id)
			  and not exists (select 1 from account_blocks b where b.account_id = a.id)
			for update of a skip locked
			""")
	List<Long> lockExpiredRegistrations(@Nullable String email, Instant registeredBefore, Instant now);

	@Modifying
	@Query(nativeQuery = true, value = "delete from auth_tokens where account_id in (:ids)")
	void deleteTokens(Collection<Long> ids);

	@Modifying
	@Query(nativeQuery = true, value = "delete from volunteer_portfolios where account_id in (:ids)")
	void deleteVolunteerPortfolios(Collection<Long> ids);

	@Modifying
	@Query(nativeQuery = true, value = "delete from sponsor_portfolios where account_id in (:ids)")
	void deleteSponsorPortfolios(Collection<Long> ids);

	@Modifying
	@Query(nativeQuery = true, value = "delete from accounts where id in (:ids)")
	void deleteAccounts(Collection<Long> ids);

}

package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.domain.AccountType;

@Component
class JpaAccountRepository implements AccountRepository {

	private final AccountJpaRepository accounts;

	private final VolunteerPortfolioJpaRepository volunteers;

	private final SponsorPortfolioJpaRepository sponsors;

	JpaAccountRepository(AccountJpaRepository accounts, VolunteerPortfolioJpaRepository volunteers,
			SponsorPortfolioJpaRepository sponsors) {
		this.accounts = accounts;
		this.volunteers = volunteers;
		this.sponsors = sponsors;
	}

	@Override
	public long create(String email, String passwordHash, AccountType type, String organizationName, Instant now) {
		long accountId = accounts.saveAndFlush(new AccountEntity(email, passwordHash, type, now)).getId();
		switch (type) {
			case VOLUNTEER -> volunteers.save(new VolunteerPortfolioEntity(accountId, organizationName, now));
			case SPONSOR -> sponsors.save(new SponsorPortfolioEntity(accountId, organizationName, now));
		}
		return accountId;
	}

	@Override
	public Optional<AccountEmail> findEmail(long accountId) {
		return accounts.findById(accountId)
				.map(account -> new AccountEmail(account.getEmail(), account.getEmailVerifiedAt() != null));
	}

	@Override
	public void markEmailVerified(long accountId, Instant now) {
		lock(accountId).markEmailVerified(now);
	}

	@Override
	public void changePassword(long accountId, String passwordHash, Instant now) {
		lock(accountId).changePasswordHash(passwordHash, now);
	}

	@Override
	public void markVerified(long accountId, Instant now) {
		lock(accountId).markVerified(now);
	}

	@Override
	public boolean lockAndCheckVerified(long accountId) {
		return lock(accountId).isVerified();
	}

	@Override
	public int deleteExpiredRegistrations(@Nullable String email, Instant registeredBefore, Instant now) {
		List<Long> ids = accounts.lockExpiredRegistrations(email, registeredBefore, now);
		if (!ids.isEmpty()) {
			accounts.deleteTokens(ids);
			accounts.deleteVolunteerPortfolios(ids);
			accounts.deleteSponsorPortfolios(ids);
			accounts.deleteAccounts(ids);
		}
		return ids.size();
	}

	/** Hibernate ghi lại mọi cột của entity, nên phải khóa dòng để không ghi đè thay đổi đồng thời. */
	private AccountEntity lock(long accountId) {
		return accounts.lockById(accountId).orElseThrow();
	}

}

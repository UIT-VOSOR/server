package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import vosor.server.account.application.OrganizationContact;
import vosor.server.account.application.SponsorDetails;
import vosor.server.account.application.VolunteerDetails;
import vosor.server.account.application.port.PortfolioRepository;
import vosor.server.account.domain.WarningPeriod;
import vosor.server.common.UserRole;

@Component
class JpaPortfolioRepository implements PortfolioRepository {

	private final AccountJpaRepository accounts;

	private final VolunteerPortfolioJpaRepository volunteers;

	private final SponsorPortfolioJpaRepository sponsors;

	private final FieldJpaRepository fields;

	private final WarningJpaRepository warnings;

	JpaPortfolioRepository(AccountJpaRepository accounts, VolunteerPortfolioJpaRepository volunteers,
			SponsorPortfolioJpaRepository sponsors, FieldJpaRepository fields, WarningJpaRepository warnings) {
		this.accounts = accounts;
		this.volunteers = volunteers;
		this.sponsors = sponsors;
		this.fields = fields;
		this.warnings = warnings;
	}

	@Override
	public Optional<PortfolioData> find(long accountId) {
		return accounts.findById(accountId).filter(account -> account.getEmailVerifiedAt() != null).map(this::toData);
	}

	@Override
	public List<WarningPeriod> findWarnings(long accountId) {
		return warnings.findByAccountIdOrderByStartedAtDescIdDesc(accountId).stream()
				.map(warning -> new WarningPeriod(warning.getMessage(), warning.getStartedAt(), warning.getExpiresAt(),
						warning.getRemovedAt()))
				.toList();
	}

	@Override
	public void updateVolunteer(long accountId, String name, OrganizationContact contact, VolunteerDetails details,
			Set<Long> fieldIds, Instant now) {
		lock(accountId).replaceFields(fieldIds);
		VolunteerPortfolioEntity portfolio = volunteers.findByAccountId(accountId).orElseThrow();
		portfolio.update(contact, now);
		portfolio.update(name, details);
	}

	@Override
	public void updateSponsor(long accountId, String name, OrganizationContact contact, SponsorDetails details,
			Set<Long> fieldIds, Instant now) {
		lock(accountId).replaceFields(fieldIds);
		SponsorPortfolioEntity portfolio = sponsors.findByAccountId(accountId).orElseThrow();
		portfolio.update(contact, now);
		portfolio.update(name, details);
		// Để lỗi trùng mã số thuế phát sinh ngay tại đây, không phải lúc commit
		sponsors.saveAndFlush(portfolio);
	}

	@Override
	public @Nullable String replaceLogo(long accountId, @Nullable String logoKey, Instant now) {
		return portfolioOf(lock(accountId)).replaceLogo(logoKey, now);
	}

	private AccountEntity lock(long accountId) {
		return accounts.lockById(accountId).orElseThrow();
	}

	private PortfolioEntity portfolioOf(AccountEntity account) {
		return switch (account.getAccountType()) {
			case VOLUNTEER -> volunteers.findByAccountId(account.getId()).orElseThrow();
			case SPONSOR -> sponsors.findByAccountId(account.getId()).orElseThrow();
		};
	}

	private PortfolioData toData(AccountEntity account) {
		PortfolioEntity portfolio = portfolioOf(account);
		List<FieldItem> accountFields = account.getFieldIds().isEmpty() ? List.of()
				: fields.findByIdInOrderByName(account.getFieldIds()).stream().map(JpaFieldRepository::toItem).toList();
		return new PortfolioData(account.getId(),
				portfolio instanceof VolunteerPortfolioEntity ? UserRole.VOLUNTEER : UserRole.SPONSOR,
				account.getStatus(), account.isVerified(), portfolio.getName(), portfolio.getLogoKey(),
				portfolio.getContact(), accountFields,
				portfolio instanceof VolunteerPortfolioEntity volunteer ? volunteer.getDetails() : null,
				portfolio instanceof SponsorPortfolioEntity sponsor ? sponsor.getDetails() : null);
	}

}

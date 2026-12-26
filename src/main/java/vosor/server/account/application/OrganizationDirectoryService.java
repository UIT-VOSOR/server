package vosor.server.account.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.application.port.AccountRepository.AccountEmail;
import vosor.server.account.application.port.OrganizationRepository;
import vosor.server.account.application.port.OrganizationRepository.OrganizationData;
import vosor.server.common.FileStorage;

@Service
@Transactional(readOnly = true)
class OrganizationDirectoryService implements OrganizationDirectory {

	private final OrganizationRepository organizations;

	private final AccountRepository accounts;

	private final FileStorage files;

	OrganizationDirectoryService(OrganizationRepository organizations, AccountRepository accounts, FileStorage files) {
		this.organizations = organizations;
		this.accounts = accounts;
		this.files = files;
	}

	@Override
	public Map<Long, Organization> findByAccountIds(Collection<Long> accountIds) {
		return index(organizations.findByAccountIds(accountIds), Organization::accountId);
	}

	@Override
	public Map<Long, Organization> findByVolunteerPortfolioIds(Collection<Long> portfolioIds) {
		return index(organizations.findByVolunteerPortfolioIds(portfolioIds), Organization::portfolioId);
	}

	@Override
	public Map<Long, Organization> findBySponsorPortfolioIds(Collection<Long> portfolioIds) {
		return index(organizations.findBySponsorPortfolioIds(portfolioIds), Organization::portfolioId);
	}

	@Override
	public Optional<Organization> findPublic(long accountId) {
		return organizations.findPublic(accountId).map(this::toOrganization);
	}

	@Override
	public Optional<String> findLoginEmail(long accountId) {
		return accounts.findEmail(accountId).map(AccountEmail::address);
	}

	@Override
	public Set<Long> findBlockedAccountIds() {
		return organizations.findBlockedAccountIds();
	}

	private Map<Long, Organization> index(List<OrganizationData> rows, Function<Organization, Long> key) {
		return rows.stream().map(this::toOrganization).collect(Collectors.toMap(key, Function.identity()));
	}

	private Organization toOrganization(OrganizationData data) {
		String logoKey = data.logoKey();
		return new Organization(data.accountId(), data.portfolioId(), data.role(), data.name(),
				logoKey != null ? files.createDownloadUrl(logoKey, null) : null, data.verified(), data.status());
	}

}

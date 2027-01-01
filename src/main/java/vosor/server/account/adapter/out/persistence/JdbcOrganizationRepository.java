package vosor.server.account.adapter.out.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.account.application.port.OrganizationRepository;
import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

@Component
class JdbcOrganizationRepository implements OrganizationRepository {

	private static final String SELECT = """
			select a.id as account_id, a.account_type, a.status, a.is_verified,
			       coalesce(v.id, s.id) as portfolio_id,
			       coalesce(v.org_name, s.company_name) as name,
			       coalesce(v.logo_url, s.logo_url) as logo_key
			from accounts a
			left join volunteer_portfolios v on v.account_id = a.id
			left join sponsor_portfolios s on s.account_id = a.id
			where\s""";

	private final JdbcClient jdbc;

	JdbcOrganizationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<OrganizationData> findByAccountIds(Collection<Long> accountIds) {
		return find("a.id in (:ids)", accountIds);
	}

	@Override
	public List<OrganizationData> findByVolunteerPortfolioIds(Collection<Long> portfolioIds) {
		return find("v.id in (:ids)", portfolioIds);
	}

	@Override
	public List<OrganizationData> findBySponsorPortfolioIds(Collection<Long> portfolioIds) {
		return find("s.id in (:ids)", portfolioIds);
	}

	@Override
	public Optional<OrganizationData> findPublic(long accountId) {
		return find("a.email_verified_at is not null and a.id in (:ids)", List.of(accountId)).stream().findFirst();
	}

	@Override
	public Set<Long> findBlockedAccountIds() {
		return jdbc.sql("select id from accounts where status = 'BLOCKED'").query(Long.class).set();
	}

	private List<OrganizationData> find(String condition, Collection<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.sql(SELECT + condition).param("ids", ids)
				.query((rs, rowNum) -> new OrganizationData(rs.getLong("account_id"), rs.getLong("portfolio_id"),
						UserRole.valueOf(rs.getString("account_type")), rs.getString("name"),
						rs.getString("logo_key"), rs.getBoolean("is_verified"),
						AccountStatus.valueOf(rs.getString("status"))))
				.list();
	}

}

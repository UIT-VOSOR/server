package vosor.server.portfolio.adapter.out.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageInfo.Item;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.application.port.CatalogRepository;

@Component
class JdbcCatalogRepository implements CatalogRepository {

	private final JdbcClient jdbc;

	JdbcCatalogRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<ProposalInfo> findProposals(Collection<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		return jdbc.sql(CatalogRows.SELECT_PROPOSALS + "p.id in (:ids)").param("ids", ids)
				.query((rs, rowNum) -> CatalogRows.proposal(rs)).list();
	}

	@Override
	public List<PackageInfo> findPackages(Collection<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		Map<Long, List<Item>> items = CatalogRows.items(jdbc, ids);
		return jdbc.sql(CatalogRows.SELECT_PACKAGES + "p.id in (:ids)").param("ids", ids)
				.query((rs, rowNum) -> CatalogRows.packageInfo(rs, items)).list();
	}

	@Override
	public Set<Long> findProposalIds(long volunteerPortfolioId) {
		return jdbc.sql("select id from proposals where volunteer_portfolio_id = ?").param(volunteerPortfolioId)
				.query(Long.class).set();
	}

}

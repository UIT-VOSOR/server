package vosor.server.portfolio.adapter.out.persistence;

import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.account.FieldUsage.UsageCount;
import vosor.server.portfolio.CatalogStatistics.OpenCounts;
import vosor.server.portfolio.application.port.CatalogUsageRepository;

@Component
class JdbcCatalogUsageRepository implements CatalogUsageRepository {

	private final JdbcClient jdbc;

	JdbcCatalogUsageRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public OpenCounts countOpen() {
		return jdbc.sql("""
				select (select count(*) from proposals where status = 'OPEN') as proposals,
				       (select count(*) from packages where status = 'OPEN') as packages
				""").query((rs, rowNum) -> new OpenCounts(rs.getLong("proposals"), rs.getLong("packages"))).single();
	}

	@Override
	public Map<Long, UsageCount> countByField() {
		Map<Long, UsageCount> counts = new HashMap<>();
		RowCallbackHandler collect = rs -> counts.put(rs.getLong("field_id"),
				new UsageCount(rs.getLong("proposals"), rs.getLong("packages")));
		jdbc.sql("""
				select field_id, sum(proposals) as proposals, sum(packages) as packages
				from (select field_id, 1 as proposals, 0 as packages from proposal_fields
				      union all select field_id, 0, 1 from package_fields) u
				group by field_id
				""").query(collect);
		return counts;
	}

}

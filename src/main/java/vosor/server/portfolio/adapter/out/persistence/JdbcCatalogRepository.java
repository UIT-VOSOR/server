package vosor.server.portfolio.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageInfo.Item;
import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ScaleLevel;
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
		return jdbc.sql("""
				select p.*, array(select f.field_id from proposal_fields f where f.proposal_id = p.id
				                  order by f.field_id) as field_ids
				from proposals p where p.id in (:ids)
				""").param("ids", ids).query((rs, rowNum) -> {
			String scaleLevel = rs.getString("scale_level");
			return new ProposalInfo(rs.getLong("id"), rs.getLong("volunteer_portfolio_id"), rs.getString("name"),
					rs.getString("description"), rs.getObject("participant_count", Integer.class),
					scaleLevel != null ? ScaleLevel.valueOf(scaleLevel) : null, rs.getString("location"),
					rs.getObject("start_date", LocalDate.class), rs.getObject("end_date", LocalDate.class),
					rs.getBigDecimal("required_budget"), rs.getString("offered_benefits"),
					OpenStatus.valueOf(rs.getString("status")), fieldIds(rs));
		}).list();
	}

	@Override
	public List<PackageInfo> findPackages(Collection<Long> ids) {
		if (ids.isEmpty()) {
			return List.of();
		}
		record ItemRow(long packageId, Item item) {
		}
		Map<Long, List<Item>> items = jdbc.sql("""
				select package_id, name, quantity, unit, estimated_value from package_items
				where package_id in (:ids) order by sort_order, id
				""").param("ids", ids)
				.query((rs, rowNum) -> new ItemRow(rs.getLong("package_id"), new Item(rs.getString("name"),
						rs.getInt("quantity"), rs.getString("unit"), rs.getBigDecimal("estimated_value"))))
				.list().stream()
				.collect(Collectors.groupingBy(ItemRow::packageId,
						Collectors.mapping(ItemRow::item, Collectors.toList())));
		return jdbc.sql("""
				select p.*, array(select f.field_id from package_fields f where f.package_id = p.id
				                  order by f.field_id) as field_ids
				from packages p where p.id in (:ids)
				""").param("ids", ids)
				.query((rs, rowNum) -> new PackageInfo(rs.getLong("id"), rs.getLong("sponsor_portfolio_id"),
						rs.getString("name"), rs.getString("description"), PackageType.valueOf(rs.getString("type")),
						rs.getBigDecimal("cash_amount"), rs.getString("expected_benefits"),
						OpenStatus.valueOf(rs.getString("status")), fieldIds(rs),
						items.getOrDefault(rs.getLong("id"), List.of())))
				.list();
	}

	@Override
	public Set<Long> findProposalIds(long volunteerPortfolioId) {
		return jdbc.sql("select id from proposals where volunteer_portfolio_id = ?").param(volunteerPortfolioId)
				.query(Long.class).set();
	}

	private static List<Long> fieldIds(ResultSet rs) throws SQLException {
		return List.of((Long[]) rs.getArray("field_ids").getArray());
	}

}

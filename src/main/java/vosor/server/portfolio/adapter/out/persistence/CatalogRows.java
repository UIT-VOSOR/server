package vosor.server.portfolio.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPageRequest;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageInfo.Item;
import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ScaleLevel;
import vosor.server.portfolio.application.CustomField;

/** Phần dùng chung khi đọc, ghi Proposal và Package bằng JDBC. */
final class CatalogRows {

	static final String SELECT_PROPOSALS = """
			select p.*, array(select f.field_id from proposal_fields f where f.proposal_id = p.id
			                  order by f.field_id) as field_ids
			from proposals p where\s""";

	static final String SELECT_PACKAGES = """
			select p.*, array(select f.field_id from package_fields f where f.package_id = p.id
			                  order by f.field_id) as field_ids
			from packages p where\s""";

	/** Điều kiện và thứ tự của một trang, với bảng có bí danh {@code p}; tham số do {@link #page} gắn. */
	static final String PAGE = """
			 and (cast(:createdAt as timestamptz) is null or (p.created_at, p.id) < (:createdAt, :id))
			order by p.created_at desc, p.id desc limit :fetchSize
			""";

	private CatalogRows() {
	}

	static ProposalInfo proposal(ResultSet rs) throws SQLException {
		String scaleLevel = rs.getString("scale_level");
		return new ProposalInfo(rs.getLong("id"), rs.getLong("volunteer_portfolio_id"), rs.getString("name"),
				rs.getString("description"), rs.getObject("participant_count", Integer.class),
				scaleLevel != null ? ScaleLevel.valueOf(scaleLevel) : null, rs.getString("location"),
				rs.getObject("start_date", LocalDate.class), rs.getObject("end_date", LocalDate.class),
				rs.getBigDecimal("required_budget"), rs.getString("offered_benefits"),
				OpenStatus.valueOf(rs.getString("status")), fieldIds(rs));
	}

	/** @param items hiện vật theo id Package, đọc trước bằng {@link #items} */
	static PackageInfo packageInfo(ResultSet rs, Map<Long, List<Item>> items) throws SQLException {
		return new PackageInfo(rs.getLong("id"), rs.getLong("sponsor_portfolio_id"), rs.getString("name"),
				rs.getString("description"), PackageType.valueOf(rs.getString("type")),
				rs.getBigDecimal("cash_amount"), rs.getString("expected_benefits"),
				OpenStatus.valueOf(rs.getString("status")), fieldIds(rs),
				items.getOrDefault(rs.getLong("id"), List.of()));
	}

	static Map<Long, List<Item>> items(JdbcClient jdbc, Collection<Long> packageIds) {
		record ItemRow(long packageId, Item item) {
		}
		return jdbc.sql("""
				select package_id, id, name, quantity, unit, estimated_value from package_items
				where package_id = any(cast(? as bigint[])) order by sort_order, id
				""").param(array(packageIds))
				.query((rs, rowNum) -> new ItemRow(rs.getLong("package_id"), new Item(rs.getLong("id"),
						rs.getString("name"), rs.getInt("quantity"), rs.getString("unit"),
						rs.getBigDecimal("estimated_value"))))
				.list().stream()
				.collect(Collectors.groupingBy(ItemRow::packageId,
						Collectors.mapping(ItemRow::item, Collectors.toList())));
	}

	/**
	 * @param table {@code proposal_custom_fields} hoặc {@code package_custom_fields}
	 * @param ownerColumn cột trỏ tới Proposal/Package
	 */
	static Map<Long, List<CustomField>> customFields(JdbcClient jdbc, String table, String ownerColumn,
			Collection<Long> ownerIds) {
		record FieldRow(long ownerId, CustomField field) {
		}
		return jdbc.sql("""
				select %2$s as owner_id, label, value from %1$s where %2$s = any(cast(? as bigint[]))
				order by sort_order, id
				""".formatted(table, ownerColumn)).param(array(ownerIds))
				.query((rs, rowNum) -> new FieldRow(rs.getLong("owner_id"),
						new CustomField(rs.getString("label"), rs.getString("value"))))
				.list().stream()
				.collect(Collectors.groupingBy(FieldRow::ownerId,
						Collectors.mapping(FieldRow::field, Collectors.toList())));
	}

	/** Thay toàn bộ lĩnh vực và trường tùy biến; {@code prefix} là {@code proposal} hoặc {@code package}. */
	static void replaceFields(JdbcClient jdbc, String prefix, long ownerId, Collection<Long> fieldIds,
			List<CustomField> customFields) {
		jdbc.sql("delete from %1$s_fields where %1$s_id = ?".formatted(prefix)).param(ownerId).update();
		jdbc.sql("insert into %1$s_fields (%1$s_id, field_id) select ?, unnest(cast(? as bigint[]))"
				.formatted(prefix)).params(ownerId, array(fieldIds)).update();
		jdbc.sql("delete from %1$s_custom_fields where %1$s_id = ?".formatted(prefix)).param(ownerId).update();
		for (int i = 0; i < customFields.size(); i++) {
			CustomField field = customFields.get(i);
			jdbc.sql("""
					insert into %1$s_custom_fields (%1$s_id, label, value, sort_order)
					values (:ownerId, :label, :value, :sortOrder)
					""".formatted(prefix)).param("ownerId", ownerId).param("label", field.label())
					.param("value", field.value()).param("sortOrder", i).update();
		}
	}

	static StatementSpec page(StatementSpec query, CursorPageRequest page) {
		Cursor after = page.after();
		return query.param("createdAt", after != null ? after.createdAt().atOffset(ZoneOffset.UTC) : null)
				.param("id", after != null ? after.id() : 0).param("fetchSize", page.fetchSize());
	}

	static Instant instant(ResultSet rs, String column) throws SQLException {
		return rs.getObject(column, OffsetDateTime.class).toInstant();
	}

	/** Giá trị mảng của PostgreSQL, dùng với {@code cast(... as bigint[])}. */
	static String array(Collection<Long> values) {
		return values.stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"));
	}

	private static List<Long> fieldIds(ResultSet rs) throws SQLException {
		return List.of((Long[]) rs.getArray("field_ids").getArray());
	}

}

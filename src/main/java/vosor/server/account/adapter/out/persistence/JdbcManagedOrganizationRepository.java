package vosor.server.account.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.account.WarningCause;
import vosor.server.account.WarningReason;
import vosor.server.account.application.ManagedOrganization;
import vosor.server.account.application.ManagedOrganization.AdminName;
import vosor.server.account.application.ManagedOrganization.BlockEntry;
import vosor.server.account.application.OrganizationCriteria;
import vosor.server.account.application.port.ManagedOrganizationRepository;
import vosor.server.common.AccountStatus;
import vosor.server.common.SqlListQuery;
import vosor.server.common.UserRole;

@Component
class JdbcManagedOrganizationRepository implements ManagedOrganizationRepository {

	private static final String FROM = """
			 from accounts a
			left join volunteer_portfolios v on v.account_id = a.id
			left join sponsor_portfolios s on s.account_id = a.id
			where a.email_verified_at is not null
			""";

	private static final String SELECT = "select a.id, a.account_type, coalesce(v.org_name, s.company_name) as name, "
			+ "a.email, a.status, a.is_verified, a.created_at" + FROM;

	private static final Map<String, String> SORT_COLUMNS = Map.of("accountId", "a.id", "createdAt", "a.created_at",
			"email", "a.email", "name", "coalesce(v.org_name, s.company_name)", "status", "a.status");

	private final JdbcClient jdbc;

	JdbcManagedOrganizationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Page<ManagedOrganization> search(OrganizationCriteria criteria, Pageable pageable) {
		StringBuilder where = new StringBuilder();
		Map<String, Object> params = new HashMap<>();
		String keyword = criteria.keyword();
		if (keyword != null && !keyword.isBlank()) {
			where.append(" and (").append(SqlListQuery.contains("coalesce(v.org_name, s.company_name)", "keyword"))
					.append(" or ").append(SqlListQuery.contains("a.email", "keyword")).append(")");
			params.put("keyword", SqlListQuery.containsPattern(keyword));
		}
		UserRole type = criteria.type();
		if (type != null) {
			// So sánh dạng chữ: UserRole có thêm ADMIN, không thuộc account_type
			where.append(" and a.account_type::text = :type");
			params.put("type", type.name());
		}
		AccountStatus status = criteria.status();
		if (status != null) {
			where.append(" and a.status = cast(:status as account_status)");
			params.put("status", status.name());
		}
		if (criteria.verified() != null) {
			where.append(" and a.is_verified = :verified");
			params.put("verified", criteria.verified());
		}
		long total = jdbc.sql("select count(*)" + FROM + where).params(params).query(Long.class).single();
		params.put("limit", pageable.getPageSize());
		params.put("offset", pageable.getOffset());
		List<ManagedOrganization> rows = jdbc.sql(SELECT + where
				+ SqlListQuery.orderBy(pageable.getSort(), SORT_COLUMNS, "a.id") + " limit :limit offset :offset")
				.params(params).query(JdbcManagedOrganizationRepository::organization).list();
		return new PageImpl<>(rows, pageable, total);
	}

	@Override
	public Optional<ManagedOrganization> find(long accountId) {
		return jdbc.sql(SELECT + " and a.id = :id").param("id", accountId)
				.query(JdbcManagedOrganizationRepository::organization).optional();
	}

	@Override
	public List<WarningData> findWarnings(long accountId) {
		return jdbc.sql("""
				select w.*, i.full_name as issued_by_name, r.full_name as removed_by_name,
				       coalesce(w.violation_report_id, w.post_id, w.present_session_id) as reference_id
				from warnings w join admins i on i.id = w.admin_id left join admins r on r.id = w.removed_by
				where w.account_id = ? order by w.started_at desc, w.id desc
				""").param(accountId)
				.query((rs, rowNum) -> new WarningData(rs.getLong("id"), rs.getString("message"),
						new WarningCause(WarningReason.valueOf(rs.getString("reason")),
								rs.getObject("reference_id", Long.class)),
						new AdminName(rs.getLong("admin_id"), rs.getString("issued_by_name")),
						instant(rs, "started_at"), instant(rs, "expires_at"), instantOrNull(rs, "removed_at"),
						adminOrNull(rs, "removed_by")))
				.list();
	}

	@Override
	public List<BlockEntry> findBlocks(long accountId) {
		return jdbc.sql("""
				select b.*, i.full_name as blocked_by_name, u.full_name as unblocked_by_name
				from account_blocks b join admins i on i.id = b.admin_id left join admins u on u.id = b.unblocked_by
				where b.account_id = ? order by b.blocked_at desc, b.id desc
				""").param(accountId)
				.query((rs, rowNum) -> new BlockEntry(rs.getLong("id"), rs.getString("reason"),
						rs.getObject("violation_report_id", Long.class),
						new AdminName(rs.getLong("admin_id"), rs.getString("blocked_by_name")),
						instant(rs, "blocked_at"), instantOrNull(rs, "unblocked_at"),
						adminOrNull(rs, "unblocked_by")))
				.list();
	}

	private static ManagedOrganization organization(ResultSet rs, int rowNum) throws SQLException {
		return new ManagedOrganization(rs.getLong("id"), UserRole.valueOf(rs.getString("account_type")),
				rs.getString("name"), rs.getString("email"), AccountStatus.valueOf(rs.getString("status")),
				rs.getBoolean("is_verified"), instant(rs, "created_at"));
	}

	private static @Nullable AdminName adminOrNull(ResultSet rs, String column) throws SQLException {
		Long id = rs.getObject(column, Long.class);
		return id != null ? new AdminName(id, rs.getString(column + "_name")) : null;
	}

	private static Instant instant(ResultSet rs, String column) throws SQLException {
		return Objects.requireNonNull(instantOrNull(rs, column));
	}

	private static @Nullable Instant instantOrNull(ResultSet rs, String column) throws SQLException {
		OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
		return value != null ? value.toInstant() : null;
	}

}

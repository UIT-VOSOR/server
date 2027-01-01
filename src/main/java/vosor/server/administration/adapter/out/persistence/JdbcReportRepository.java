package vosor.server.administration.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.administration.ReportAction;
import vosor.server.administration.ReportStatus;
import vosor.server.administration.ReportTargetType;
import vosor.server.administration.application.ReportData;
import vosor.server.administration.application.port.ReportRepository;
import vosor.server.common.SqlListQuery;

@Component
class JdbcReportRepository implements ReportRepository {

	private static final String SELECT = """
			select r.id, r.reporter_account_id, r.target_type, coalesce(r.target_account_id, r.target_post_id) as target_id,
			       r.reason, r.status, r.created_at, r.handled_by, r.handled_at, r.admin_note
			""";

	private static final Map<String, String> SORT_COLUMNS = Map.of("id", "r.id", "createdAt", "r.created_at",
			"handledAt", "r.handled_at");

	private final JdbcClient jdbc;

	JdbcReportRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public OptionalLong create(long reporterAccountId, ReportTargetType targetType, long targetId, String reason) {
		String targetColumn = switch (targetType) {
			case PORTFOLIO -> "target_account_id";
			case POST -> "target_post_id";
		};
		return jdbc.sql("""
				insert into violation_reports (reporter_account_id, target_type, %s, reason)
				values (:reporter, cast(:targetType as report_target_type), :targetId, :reason)
				on conflict do nothing returning id
				""".formatted(targetColumn))
				.param("reporter", reporterAccountId).param("targetType", targetType.name())
				.param("targetId", targetId).param("reason", reason)
				.query(Long.class).stream().mapToLong(Long::longValue).findFirst();
	}

	@Override
	public Optional<ReportData> find(long reportId) {
		return jdbc.sql(SELECT + " from violation_reports r where r.id = ?").param(reportId)
				.query(JdbcReportRepository::map).optional();
	}

	@Override
	public Optional<ReportData> lock(long reportId) {
		return jdbc.sql(SELECT + " from violation_reports r where r.id = ? for update").param(reportId)
				.query(JdbcReportRepository::map).optional();
	}

	@Override
	public Page<ReportData> search(@Nullable ReportStatus status, @Nullable ReportTargetType targetType,
			Pageable pageable) {
		StringBuilder from = new StringBuilder(" from violation_reports r where true");
		Map<String, Object> params = new HashMap<>();
		if (status != null) {
			from.append(" and r.status = cast(:status as report_status)");
			params.put("status", status.name());
		}
		if (targetType != null) {
			from.append(" and r.target_type = cast(:targetType as report_target_type)");
			params.put("targetType", targetType.name());
		}
		long total = jdbc.sql("select count(*)" + from).params(params).query(Long.class).single();
		params.put("limit", pageable.getPageSize());
		params.put("offset", pageable.getOffset());
		List<ReportData> rows = jdbc.sql(SELECT + from
				+ SqlListQuery.orderBy(pageable.getSort(), SORT_COLUMNS, "r.id") + " limit :limit offset :offset")
				.params(params).query(JdbcReportRepository::map).list();
		return new PageImpl<>(rows, pageable, total);
	}

	@Override
	public Map<Long, Set<ReportAction>> findActions(Collection<Long> reportIds) {
		Map<Long, Set<ReportAction>> actions = new HashMap<>();
		if (reportIds.isEmpty()) {
			return actions;
		}
		RowCallbackHandler collect = rs -> actions
				.computeIfAbsent(rs.getLong("violation_report_id"), id -> EnumSet.noneOf(ReportAction.class))
				.add(ReportAction.valueOf(rs.getString("action")));
		jdbc.sql("select violation_report_id, action from report_actions where violation_report_id in (:ids)")
				.param("ids", reportIds).query(collect);
		return actions;
	}

	@Override
	public void close(long reportId, ReportStatus status, Set<ReportAction> actions, long adminId,
			@Nullable String note, Instant now) {
		OffsetDateTime handledAt = now.atOffset(ZoneOffset.UTC);
		jdbc.sql("""
				update violation_reports set status = cast(? as report_status), handled_by = ?, handled_at = ?,
				                             admin_note = ?
				where id = ?
				""").params(status.name(), adminId, handledAt, note, reportId).update();
		for (ReportAction action : actions) {
			jdbc.sql("""
					insert into report_actions (violation_report_id, action, created_at)
					values (?, cast(? as report_action_type), ?)
					""").params(reportId, action.name(), handledAt).update();
		}
	}

	@Override
	public long countPending() {
		return jdbc.sql("select count(*) from violation_reports where status = 'PENDING'").query(Long.class).single();
	}

	private static ReportData map(ResultSet rs, int rowNum) throws SQLException {
		OffsetDateTime handledAt = rs.getObject("handled_at", OffsetDateTime.class);
		return new ReportData(rs.getLong("id"), rs.getLong("reporter_account_id"),
				ReportTargetType.valueOf(rs.getString("target_type")), rs.getLong("target_id"),
				rs.getString("reason"), ReportStatus.valueOf(rs.getString("status")),
				rs.getObject("created_at", OffsetDateTime.class).toInstant(), rs.getObject("handled_by", Long.class),
				handledAt != null ? handledAt.toInstant() : null, rs.getString("admin_note"));
	}

}

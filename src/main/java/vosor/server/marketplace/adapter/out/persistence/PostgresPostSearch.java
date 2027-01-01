package vosor.server.marketplace.adapter.out.persistence;

import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.Viewer;
import vosor.server.common.VisibilityFilter;
import vosor.server.marketplace.application.PostCriteria;
import vosor.server.marketplace.application.port.PostSearch;
import vosor.server.marketplace.domain.Post;
import vosor.server.portfolio.ScaleLevel;

/** Tìm kiếm bằng full-text và trigram của PostgreSQL trên bảng đọc {@code post_search} (AD-12). */
@Component
class PostgresPostSearch implements PostSearch {

	/** Trigram không dùng được index với chuỗi ngắn hơn. */
	private static final int MIN_TRIGRAM_LENGTH = 3;

	/** Chữ thường, bỏ dấu, gộp khoảng trắng; áp cho cả nội dung lẫn từ khóa để hai bên so khớp được. */
	private static final String NORMALIZE = """
			lower(unaccent(btrim(regexp_replace(normalize(cast(:text as text), NFC), '\\s+', ' ', 'g'))))""";

	private final JdbcClient jdbc;

	PostgresPostSearch(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public CursorPage<Post> search(Viewer viewer, PostCriteria criteria, Set<Long> hiddenAuthorIds,
			CursorPageRequest page) {
		StringBuilder sql = new StringBuilder("select ").append(PostRows.COLUMNS).append("""
				from posts p left join post_search s on s.post_id = p.id
				where p.deleted_at is null
				and p.author_account_id <> all(cast(:hiddenAuthorIds as bigint[]))
				and\s""").append(VisibilityFilter.sql("p.visibility", "p.author_account_id"));
		Map<String, Object> params = new HashMap<>(VisibilityFilter.sqlParams(viewer));
		params.put("hiddenAuthorIds", PostRows.array(hiddenAuthorIds));

		addKeyword(sql, params, criteria.keyword());
		if (!criteria.fieldIds().isEmpty()) {
			add(sql, params, "s.field_ids && cast(:fieldIds as bigint[])", "fieldIds",
					PostRows.array(criteria.fieldIds()));
		}
		if (!criteria.scaleLevels().isEmpty()) {
			add(sql, params, "s.scale_level = any(cast(:scaleLevels as scale_level[]))", "scaleLevels",
					PostRows.array(criteria.scaleLevels()));
		}
		add(sql, params, "s.participant_count >= :minParticipants", "minParticipants", criteria.minParticipants());
		add(sql, params, "s.participant_count <= :maxParticipants", "maxParticipants", criteria.maxParticipants());
		add(sql, params, "s.required_budget >= :minBudget", "minBudget", criteria.minBudget());
		add(sql, params, "s.required_budget <= :maxBudget", "maxBudget", criteria.maxBudget());
		add(sql, params, "cast(:packageType as package_type) = any(s.package_types)", "packageType",
				criteria.packageType() != null ? criteria.packageType().name() : null);
		addCashAmount(sql, params, criteria);

		Cursor after = page.after();
		if (after != null) {
			sql.append(" and (p.created_at, p.id) < (:afterCreatedAt, :afterId)");
			params.put("afterCreatedAt", after.createdAt().atOffset(ZoneOffset.UTC));
			params.put("afterId", after.id());
		}
		sql.append(" order by p.created_at desc, p.id desc limit :fetchSize");
		params.put("fetchSize", page.fetchSize());

		List<Post> rows = jdbc.sql(sql.toString()).params(params).query(PostRows::map).list();
		return CursorPage.of(rows, page, post -> new Cursor(post.createdAt(), post.id()));
	}

	@Override
	public void index(long postId, Document document) {
		ScaleLevel scaleLevel = document.scaleLevel();
		jdbc.sql("""
				insert into post_search (post_id, search_text, field_ids, participant_count, scale_level,
				                         required_budget, package_types, cash_amounts)
				values (:postId, %s, cast(:fieldIds as bigint[]), cast(:participantCount as integer),
				        cast(:scaleLevel as scale_level), cast(:requiredBudget as numeric),
				        cast(:packageTypes as package_type[]), cast(:cashAmounts as numeric[]))
				on conflict (post_id) do update set
				    search_text = excluded.search_text, field_ids = excluded.field_ids,
				    participant_count = excluded.participant_count, scale_level = excluded.scale_level,
				    required_budget = excluded.required_budget, package_types = excluded.package_types,
				    cash_amounts = excluded.cash_amounts, updated_at = now()
				""".formatted(NORMALIZE))
				.param("postId", postId).param("text", document.text())
				.param("fieldIds", PostRows.array(document.fieldIds()))
				.param("participantCount", document.participantCount())
				.param("scaleLevel", scaleLevel != null ? scaleLevel.name() : null)
				.param("requiredBudget", document.requiredBudget())
				.param("packageTypes", PostRows.array(document.packageTypes()))
				.param("cashAmounts", PostRows.array(document.cashAmounts()))
				.update();
	}

	/** Khớp khi có đủ các từ khóa, hoặc chứa nguyên chuỗi từ khóa; không tìm gần đúng. */
	private void addKeyword(StringBuilder sql, Map<String, Object> params, @Nullable String keyword) {
		if (keyword == null) {
			return;
		}
		String normalized = jdbc.sql("select " + NORMALIZE).param("text", keyword).query(String.class).single();
		String words = "s.search_vector @@ plainto_tsquery('simple', :keyword)";
		if (normalized.length() < MIN_TRIGRAM_LENGTH) {
			add(sql, params, words, "keyword", normalized);
			return;
		}
		add(sql, params, "(" + words + " or s.search_text like :pattern)", "keyword", normalized);
		params.put("pattern", "%" + normalized.replaceAll("([\\\\%_])", "\\\\$1") + "%");
	}

	/** Có ít nhất một Package hiện kim với số tiền trong khoảng. */
	private static void addCashAmount(StringBuilder sql, Map<String, Object> params, PostCriteria criteria) {
		if (criteria.minCashAmount() == null && criteria.maxCashAmount() == null) {
			return;
		}
		sql.append(" and exists (select 1 from unnest(s.cash_amounts) as c(amount) where true");
		add(sql, params, "c.amount >= :minCashAmount", "minCashAmount", criteria.minCashAmount());
		add(sql, params, "c.amount <= :maxCashAmount", "maxCashAmount", criteria.maxCashAmount());
		sql.append(")");
	}

	private static void add(StringBuilder sql, Map<String, Object> params, String condition, String name,
			@Nullable Object value) {
		if (value != null) {
			sql.append(" and ").append(condition);
			params.put(name, value);
		}
	}

}

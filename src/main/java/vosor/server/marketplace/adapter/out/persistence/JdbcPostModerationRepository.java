package vosor.server.marketplace.adapter.out.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.common.SqlListQuery;
import vosor.server.common.Visibility;
import vosor.server.marketplace.MarketplaceStatistics.MarketplaceFigures;
import vosor.server.marketplace.ModeratedPost;
import vosor.server.marketplace.application.ManagedPostCriteria;
import vosor.server.marketplace.application.port.PostModerationRepository;
import vosor.server.marketplace.domain.Post;

@Component
class JdbcPostModerationRepository implements PostModerationRepository {

	private static final Map<String, String> SORT_COLUMNS = Map.of("id", "p.id", "createdAt", "p.created_at",
			"updatedAt", "p.updated_at");

	private final JdbcClient jdbc;

	JdbcPostModerationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Page<Post> search(ManagedPostCriteria criteria, Pageable pageable) {
		StringBuilder from = new StringBuilder(" from posts p where p.deleted_at is null");
		Map<String, Object> params = new HashMap<>();
		String keyword = criteria.keyword();
		if (keyword != null && !keyword.isBlank()) {
			from.append(" and ").append(SqlListQuery.contains("p.caption", "keyword"));
			params.put("keyword", SqlListQuery.containsPattern(keyword));
		}
		if (criteria.authorAccountId() != null) {
			from.append(" and p.author_account_id = :author");
			params.put("author", criteria.authorAccountId());
		}
		Visibility visibility = criteria.visibility();
		if (visibility != null) {
			from.append(" and p.visibility = cast(:visibility as visibility)");
			params.put("visibility", visibility.name());
		}
		long total = jdbc.sql("select count(*)" + from).params(params).query(Long.class).single();
		params.put("limit", pageable.getPageSize());
		params.put("offset", pageable.getOffset());
		List<Post> rows = jdbc.sql("select " + PostRows.COLUMNS + from
				+ SqlListQuery.orderBy(pageable.getSort(), SORT_COLUMNS, "p.id") + " limit :limit offset :offset")
				.params(params).query(PostRows::map).list();
		return new PageImpl<>(rows, pageable, total);
	}

	@Override
	public List<ModeratedPost> findIncludingDeleted(Collection<Long> postIds) {
		if (postIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				select id, author_account_id, caption, deleted_at is not null as deleted from posts where id in (:ids)
				""").param("ids", postIds)
				.query((rs, rowNum) -> new ModeratedPost(rs.getLong("id"), rs.getLong("author_account_id"),
						rs.getString("caption"), rs.getBoolean("deleted")))
				.list();
	}

	@Override
	public void deleteByAdmin(long postId, long adminId) {
		jdbc.sql("update posts set deleted_at = now(), deleted_by_admin = ?, updated_at = now() where id = ?")
				.params(adminId, postId).update();
	}

	@Override
	public MarketplaceFigures summarize(Instant from, Instant to) {
		return jdbc.sql("""
				select (select count(*) from posts
				        where deleted_at is null and created_at >= :from and created_at < :to) as posts,
				       count(*) filter (where direction = 'APPLY') as applies,
				       count(*) filter (where direction = 'INTEREST') as interests
				from connection_requests where created_at >= :from and created_at < :to
				""")
				.param("from", from.atOffset(ZoneOffset.UTC)).param("to", to.atOffset(ZoneOffset.UTC))
				.query((rs, rowNum) -> new MarketplaceFigures(rs.getLong("posts"), rs.getLong("applies"),
						rs.getLong("interests")))
				.single();
	}

}

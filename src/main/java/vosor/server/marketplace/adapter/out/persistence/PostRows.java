package vosor.server.marketplace.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import vosor.server.common.Visibility;
import vosor.server.marketplace.domain.Post;

/** Phần dùng chung khi đọc bằng JDBC. */
final class PostRows {

	/** Các cột của {@link Post}, với {@code posts} có bí danh {@code p}. */
	static final String COLUMNS = """
			p.id, p.author_account_id, p.caption, p.visibility, p.proposal_id, p.created_at, p.updated_at,
			array(select pp.package_id from post_packages pp where pp.post_id = p.id
			      order by pp.package_id) as package_ids
			""";

	private PostRows() {
	}

	static Post map(ResultSet rs, int rowNum) throws SQLException {
		return new Post(rs.getLong("id"), rs.getLong("author_account_id"), rs.getString("caption"),
				Visibility.valueOf(rs.getString("visibility")), rs.getObject("proposal_id", Long.class),
				ids(rs, "package_ids"), instant(rs, "created_at"), instant(rs, "updated_at"));
	}

	static List<Long> ids(ResultSet rs, String column) throws SQLException {
		return List.of((Long[]) rs.getArray(column).getArray());
	}

	static Instant instant(ResultSet rs, String column) throws SQLException {
		return rs.getObject(column, OffsetDateTime.class).toInstant();
	}

	/** Giá trị mảng của PostgreSQL, dùng với {@code cast(... as ...[])}; chỉ cho số và enum, không cần escape. */
	static String array(Collection<?> values) {
		return values.stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"));
	}

}

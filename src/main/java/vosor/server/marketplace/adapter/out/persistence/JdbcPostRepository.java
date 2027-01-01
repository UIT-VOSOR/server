package vosor.server.marketplace.adapter.out.persistence;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.common.Visibility;
import vosor.server.marketplace.application.port.PostRepository;
import vosor.server.marketplace.domain.Post;

@Component
class JdbcPostRepository implements PostRepository {

	private static final String FIND = "select " + PostRows.COLUMNS
			+ " from posts p where p.id = :id and p.deleted_at is null";

	private final JdbcClient jdbc;

	JdbcPostRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<Post> find(long postId) {
		return jdbc.sql(FIND).param("id", postId).query(PostRows::map).optional();
	}

	/** Khóa bằng câu lệnh riêng: câu lệnh phải chờ khóa vẫn đọc {@code post_packages} theo ảnh chụp cũ. */
	@Override
	public Optional<Post> lock(long postId) {
		jdbc.sql("select id from posts where id = ? for update").param(postId).query(Long.class).optional();
		return find(postId);
	}

	@Override
	public long create(long authorAccountId, String caption, Visibility visibility, @Nullable Long proposalId,
			Set<Long> packageIds) {
		long postId = jdbc.sql("""
				insert into posts (author_account_id, caption, visibility, proposal_id)
				values (:author, :caption, cast(:visibility as visibility), cast(:proposalId as bigint)) returning id
				""")
				.param("author", authorAccountId).param("caption", caption).param("visibility", visibility.name())
				.param("proposalId", proposalId).query(Long.class).single();
		attachPackages(postId, packageIds);
		return postId;
	}

	@Override
	public void update(long postId, String caption, Visibility visibility, @Nullable Long proposalId,
			Set<Long> packageIds) {
		jdbc.sql("""
				update posts set caption = :caption, visibility = cast(:visibility as visibility),
				                 proposal_id = cast(:proposalId as bigint), updated_at = now()
				where id = :id
				""")
				.param("caption", caption).param("visibility", visibility.name()).param("proposalId", proposalId)
				.param("id", postId).update();
		jdbc.sql("delete from post_packages where post_id = ?").param(postId).update();
		attachPackages(postId, packageIds);
	}

	@Override
	public void delete(long postId) {
		jdbc.sql("update posts set deleted_at = now(), updated_at = now() where id = ?").param(postId).update();
	}

	@Override
	public List<Long> findIdsByProposal(long proposalId) {
		return jdbc.sql("select id from posts where proposal_id = ? and deleted_at is null order by id")
				.param(proposalId).query(Long.class).list();
	}

	@Override
	public List<Long> findIdsByPackage(long packageId) {
		return jdbc.sql("""
				select p.id from posts p join post_packages pp on pp.post_id = p.id
				where pp.package_id = ? and p.deleted_at is null order by p.id
				""").param(packageId).query(Long.class).list();
	}

	private void attachPackages(long postId, Set<Long> packageIds) {
		jdbc.sql("insert into post_packages (post_id, package_id) select ?, unnest(cast(? as bigint[]))")
				.params(postId, PostRows.array(packageIds)).update();
	}

}

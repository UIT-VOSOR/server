package vosor.server.common;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.TestcontainersConfiguration;
import vosor.server.account.AccountFixtures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/** Bộ lọc JPA và SQL chạy trên bảng posts thật phải cho đúng kết quả như {@link Viewer#canView}. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class VisibilityFilterTests {

	static final String FILTER = VisibilityFilter.sql("p.visibility", "p.author_account_id");

	@Autowired
	JdbcClient jdbc;

	@Autowired
	EntityManager entityManager;

	long owner;

	long other;

	final List<SamplePost> posts = new ArrayList<>();

	record SamplePost(long id, Visibility visibility, long author) {
	}

	@BeforeEach
	void createPosts() {
		AccountFixtures fixtures = new AccountFixtures(jdbc);
		owner = fixtures.account("SPONSOR").id();
		other = fixtures.account("SPONSOR").id();
		long third = fixtures.account("VOLUNTEER").id();
		for (Visibility visibility : Visibility.values()) {
			for (long author : List.of(owner, third)) {
				long id = jdbc.sql("""
						insert into posts (author_account_id, caption, visibility)
						values (?, 'Bài', cast(? as visibility)) returning id
						""").params(author, visibility.name()).query(Long.class).single();
				posts.add(new SamplePost(id, visibility, author));
			}
		}
	}

	@ParameterizedTest
	@EnumSource(SampleViewer.class)
	void sqlAndJpaFiltersAgreeWithObjectCheck(SampleViewer sample) {
		Viewer viewer = sample.viewer(owner, other);
		List<Long> expected = posts.stream().filter(post -> viewer.canView(post.visibility(), post.author()))
				.map(SamplePost::id).toList();
		List<Long> ids = posts.stream().map(SamplePost::id).toList();

		List<Long> bySql = jdbc.sql("select p.id from posts p where p.id in (:ids) and " + FILTER)
				.params(VisibilityFilter.sqlParams(viewer)).param("ids", ids).query(Long.class).list();
		Specification<PostRow> inSample = (root, query, builder) -> root.get("id").in(ids);
		List<Long> byJpa = new SimpleJpaRepository<>(PostRow.class, entityManager)
				.findAll(inSample.and(VisibilityFilter.specification(viewer, "visibility", "authorAccountId")))
				.stream().map(row -> row.id).toList();

		assertThat(expected).isNotEmpty();
		assertThat(bySql).containsExactlyInAnyOrderElementsOf(expected);
		assertThat(byJpa).containsExactlyInAnyOrderElementsOf(expected);
	}

	/** Lọc nằm trong truy vấn nên trang vẫn đủ phần tử dù bài mới nhất không xem được. */
	@Test
	void filtersBeforePaging() {
		List<Long> page = jdbc.sql("select p.id from posts p where p.id in (:ids) and " + FILTER
				+ " order by p.created_at desc, p.id desc limit 2")
				.params(VisibilityFilter.sqlParams(Viewer.of(null)))
				.param("ids", posts.stream().map(SamplePost::id).toList()).query(Long.class).list();

		assertThat(page).hasSize(2);
	}

	@ParameterizedTest
	@ValueSource(strings = { "p.visibility) or (true", "p.visibility; drop table posts", "a.b.c", "" })
	void rejectsAnythingButColumnName(String column) {
		assertThatIllegalArgumentException().isThrownBy(() -> VisibilityFilter.sql(column, "p.author_account_id"));
	}

	@Entity(name = "VisibilityFilterTestPost")
	@Table(name = "posts")
	static class PostRow {

		@Id
		Long id;

		Long authorAccountId;

		@Enumerated(EnumType.STRING)
		@JdbcTypeCode(SqlTypes.NAMED_ENUM)
		Visibility visibility;

	}

}

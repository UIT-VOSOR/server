package vosor.server.account.adapter.out.persistence;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.account.application.port.FieldRepository;
import vosor.server.account.application.port.PortfolioRepository.FieldItem;

@Component
class JpaFieldRepository implements FieldRepository {

	private final FieldJpaRepository fields;

	private final JdbcClient jdbc;

	JpaFieldRepository(FieldJpaRepository fields, JdbcClient jdbc) {
		this.fields = fields;
		this.jdbc = jdbc;
	}

	@Override
	public List<FieldItem> findAll() {
		return fields.findAllByOrderByName().stream().map(JpaFieldRepository::toItem).toList();
	}

	@Override
	public boolean allExist(Set<Long> ids) {
		return fields.countByIdIn(ids) == ids.size();
	}

	@Override
	public Map<Long, Long> countOrganizations() {
		Map<Long, Long> counts = new HashMap<>();
		RowCallbackHandler collect = rs -> counts.put(rs.getLong("field_id"), rs.getLong("total"));
		jdbc.sql("select field_id, count(*) as total from account_fields group by field_id").query(collect);
		return counts;
	}

	@Override
	public Optional<FieldItem> lock(long fieldId) {
		return jdbc.sql("select name, description from fields where id = ? for update").param(fieldId)
				.query((rs, rowNum) -> new FieldItem(fieldId, rs.getString("name"), rs.getString("description")))
				.optional();
	}

	@Override
	public FieldItem create(String name, @Nullable String description, long adminId) {
		long id = jdbc.sql("insert into fields (name, description, created_by) values (?, ?, ?) returning id")
				.params(name, description, adminId).query(Long.class).single();
		return new FieldItem(id, name, description);
	}

	@Override
	public void update(FieldItem field) {
		jdbc.sql("update fields set name = ?, description = ?, updated_at = now() where id = ?")
				.params(field.name(), field.description(), field.id()).update();
	}

	@Override
	public void delete(long fieldId) {
		jdbc.sql("delete from fields where id = ?").param(fieldId).update();
	}

	static FieldItem toItem(FieldEntity field) {
		return new FieldItem(field.getId(), field.getName(), field.getDescription());
	}

}

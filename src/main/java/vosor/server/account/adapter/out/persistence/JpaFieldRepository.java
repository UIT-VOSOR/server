package vosor.server.account.adapter.out.persistence;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import vosor.server.account.application.port.FieldRepository;
import vosor.server.account.application.port.PortfolioRepository.FieldItem;

@Component
class JpaFieldRepository implements FieldRepository {

	private final FieldJpaRepository fields;

	JpaFieldRepository(FieldJpaRepository fields) {
		this.fields = fields;
	}

	@Override
	public List<FieldItem> findAll() {
		return fields.findAllByOrderByName().stream().map(JpaFieldRepository::toItem).toList();
	}

	@Override
	public boolean allExist(Set<Long> ids) {
		return fields.countByIdIn(ids) == ids.size();
	}

	static FieldItem toItem(FieldEntity field) {
		return new FieldItem(field.getId(), field.getName(), field.getDescription());
	}

}

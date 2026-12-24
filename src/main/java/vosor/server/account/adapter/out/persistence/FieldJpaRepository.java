package vosor.server.account.adapter.out.persistence;

import java.util.Collection;
import java.util.List;

import org.springframework.data.repository.Repository;

interface FieldJpaRepository extends Repository<FieldEntity, Long> {

	List<FieldEntity> findAllByOrderByName();

	List<FieldEntity> findByIdInOrderByName(Collection<Long> ids);

	long countByIdIn(Collection<Long> ids);

}

package vosor.server.account.adapter.out.persistence;

import java.util.List;

import org.springframework.data.repository.Repository;

interface WarningJpaRepository extends Repository<WarningEntity, Long> {

	List<WarningEntity> findByAccountIdOrderByStartedAtDescIdDesc(long accountId);

}

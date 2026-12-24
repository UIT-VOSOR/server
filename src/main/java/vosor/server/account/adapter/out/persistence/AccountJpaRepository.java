package vosor.server.account.adapter.out.persistence;

import java.util.Optional;

import org.springframework.data.repository.Repository;

interface AccountJpaRepository extends Repository<AccountEntity, Long> {

	Optional<AccountEntity> findByEmail(String email);

}

package vosor.server.account.adapter.out.persistence;

import java.util.Optional;

import org.springframework.data.repository.Repository;

interface AdminJpaRepository extends Repository<AdminEntity, Long> {

	Optional<AdminEntity> findByEmail(String email);

}

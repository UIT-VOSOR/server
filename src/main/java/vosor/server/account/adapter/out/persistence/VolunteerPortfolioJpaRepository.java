package vosor.server.account.adapter.out.persistence;

import java.util.Optional;

import org.springframework.data.repository.Repository;

interface VolunteerPortfolioJpaRepository extends Repository<VolunteerPortfolioEntity, Long> {

	VolunteerPortfolioEntity save(VolunteerPortfolioEntity portfolio);

	Optional<VolunteerPortfolioEntity> findByAccountId(long accountId);

}

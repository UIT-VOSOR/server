package vosor.server.account.adapter.out.persistence;

import java.util.Optional;

import org.springframework.data.repository.Repository;

interface SponsorPortfolioJpaRepository extends Repository<SponsorPortfolioEntity, Long> {

	SponsorPortfolioEntity save(SponsorPortfolioEntity portfolio);

	SponsorPortfolioEntity saveAndFlush(SponsorPortfolioEntity portfolio);

	Optional<SponsorPortfolioEntity> findByAccountId(long accountId);

}

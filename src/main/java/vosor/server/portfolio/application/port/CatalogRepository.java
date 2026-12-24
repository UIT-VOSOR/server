package vosor.server.portfolio.application.port;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;

public interface CatalogRepository {

	List<ProposalInfo> findProposals(Collection<Long> ids);

	List<PackageInfo> findPackages(Collection<Long> ids);

	Set<Long> findProposalIds(long volunteerPortfolioId);

}

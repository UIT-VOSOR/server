package vosor.server.portfolio.application;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;
import vosor.server.portfolio.application.port.CatalogRepository;

@Service
@Transactional(readOnly = true)
class CatalogService implements ProposalPackageCatalog {

	private final CatalogRepository catalog;

	CatalogService(CatalogRepository catalog) {
		this.catalog = catalog;
	}

	@Override
	public Map<Long, ProposalInfo> findProposals(Collection<Long> ids) {
		return catalog.findProposals(ids).stream()
				.collect(Collectors.toMap(ProposalInfo::id, Function.identity()));
	}

	@Override
	public Map<Long, PackageInfo> findPackages(Collection<Long> ids) {
		return catalog.findPackages(ids).stream().collect(Collectors.toMap(PackageInfo::id, Function.identity()));
	}

	@Override
	public Set<Long> findProposalIds(long volunteerPortfolioId) {
		return catalog.findProposalIds(volunteerPortfolioId);
	}

}

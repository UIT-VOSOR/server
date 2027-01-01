package vosor.server.portfolio;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** Đọc Proposal/Package cho các module khác. Id không tồn tại thì không có trong kết quả. */
public interface ProposalPackageCatalog {

	/** @return Proposal theo id */
	Map<Long, ProposalInfo> findProposals(Collection<Long> ids);

	/** @return Package theo id */
	Map<Long, PackageInfo> findPackages(Collection<Long> ids);

	Set<Long> findProposalIds(long volunteerPortfolioId);

}

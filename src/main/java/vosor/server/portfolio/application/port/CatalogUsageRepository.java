package vosor.server.portfolio.application.port;

import java.util.Map;

import vosor.server.account.FieldUsage.UsageCount;
import vosor.server.portfolio.CatalogStatistics.OpenCounts;

public interface CatalogUsageRepository {

	OpenCounts countOpen();

	/** Số Proposal, Package theo id lĩnh vực. */
	Map<Long, UsageCount> countByField();

}

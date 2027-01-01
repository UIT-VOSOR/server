package vosor.server.portfolio.application;

import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.FieldUsage;
import vosor.server.portfolio.CatalogStatistics;
import vosor.server.portfolio.application.port.CatalogUsageRepository;

/** Số liệu về Proposal/Package cho Quản trị viên (UC40, UC64). */
@Service
@Transactional(readOnly = true)
class CatalogUsageService implements CatalogStatistics, FieldUsage {

	private final CatalogUsageRepository usage;

	CatalogUsageService(CatalogUsageRepository usage) {
		this.usage = usage;
	}

	@Override
	public OpenCounts countOpen() {
		return usage.countOpen();
	}

	@Override
	public Map<Long, UsageCount> countByField() {
		return usage.countByField();
	}

}

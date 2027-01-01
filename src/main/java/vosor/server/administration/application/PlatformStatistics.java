package vosor.server.administration.application;

import java.time.LocalDate;

import vosor.server.account.AccountStatistics.AccountFigures;
import vosor.server.marketplace.MarketplaceStatistics.MarketplaceFigures;
import vosor.server.portfolio.CatalogStatistics.OpenCounts;

/**
 * Số liệu của trang Thống kê (UC40), phần Phase 1.
 *
 * @param from ngày đầu của khoảng thời gian, theo GMT+7
 * @param to ngày cuối, tính cả ngày này
 */
public record PlatformStatistics(LocalDate from, LocalDate to, AccountFigures accounts, OpenCounts open,
		long pendingReports, MarketplaceFigures marketplace) {
}

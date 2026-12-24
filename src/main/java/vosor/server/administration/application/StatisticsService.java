package vosor.server.administration.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.AccountStatistics;
import vosor.server.administration.application.port.ReportRepository;
import vosor.server.common.BusinessException;
import vosor.server.marketplace.MarketplaceStatistics;
import vosor.server.portfolio.CatalogStatistics;

/** Tổng hợp thống kê từ các module sở hữu dữ liệu (UC40). */
@Service
public class StatisticsService {

	/** Ngày tính theo GMT+7 (UC40-BR3). */
	private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final int DEFAULT_DAYS = 30;

	/** Trước khi có nền tảng; chặn ngày vượt phạm vi của CSDL. */
	private static final LocalDate EARLIEST = LocalDate.of(2020, 1, 1);

	private final AccountStatistics accounts;

	private final CatalogStatistics catalog;

	private final MarketplaceStatistics marketplace;

	private final ReportRepository reports;

	StatisticsService(AccountStatistics accounts, CatalogStatistics catalog, MarketplaceStatistics marketplace,
			ReportRepository reports) {
		this.accounts = accounts;
		this.catalog = catalog;
		this.marketplace = marketplace;
		this.reports = reports;
	}

	/**
	 * @param from ngày đầu; {@code null} là đủ 30 ngày tính tới {@code to}
	 * @param to ngày cuối, tính cả ngày này; {@code null} là hôm nay
	 */
	@Transactional(readOnly = true)
	public PlatformStatistics summarize(@Nullable LocalDate from, @Nullable LocalDate to) {
		LocalDate today = LocalDate.now(ZONE);
		LocalDate last = to != null ? to : today;
		if (last.isAfter(today) || last.isBefore(EARLIEST)) {
			throw invalidRange();
		}
		LocalDate first = from != null ? from : last.minusDays(DEFAULT_DAYS - 1);
		if (first.isAfter(last) || (from != null && first.isBefore(EARLIEST))) {
			throw invalidRange();
		}
		Instant start = first.atStartOfDay(ZONE).toInstant();
		Instant end = last.plusDays(1).atStartOfDay(ZONE).toInstant();
		return new PlatformStatistics(first, last, accounts.summarize(start, end), catalog.countOpen(),
				reports.countPending(), marketplace.summarize(start, end));
	}

	private static BusinessException invalidRange() {
		return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE",
				"Khoảng thời gian không hợp lệ: ngày đầu không được sau ngày cuối, ngày cuối không được sau hôm nay.");
	}

}

package vosor.server.account.application;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.AccountStatistics;
import vosor.server.account.application.port.AccountStatisticsRepository;

@Service
@Transactional(readOnly = true)
class AccountStatisticsService implements AccountStatistics {

	private final AccountStatisticsRepository statistics;

	AccountStatisticsService(AccountStatisticsRepository statistics) {
		this.statistics = statistics;
	}

	@Override
	public AccountFigures summarize(Instant from, Instant to) {
		return statistics.summarize(from, to);
	}

}

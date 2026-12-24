package vosor.server.account.application.port;

import java.time.Instant;

import vosor.server.account.AccountStatistics.AccountFigures;

public interface AccountStatisticsRepository {

	AccountFigures summarize(Instant from, Instant to);

}

package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.time.ZoneOffset;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.account.AccountStatistics.AccountFigures;
import vosor.server.account.application.port.AccountStatisticsRepository;

@Component
class JdbcAccountStatisticsRepository implements AccountStatisticsRepository {

	private final JdbcClient jdbc;

	JdbcAccountStatisticsRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public AccountFigures summarize(Instant from, Instant to) {
		return jdbc.sql("""
				select count(*) filter (where account_type = 'VOLUNTEER') as volunteers,
				       count(*) filter (where account_type = 'SPONSOR') as sponsors,
				       count(*) filter (where account_type = 'VOLUNTEER' and is_new) as new_volunteers,
				       count(*) filter (where account_type = 'SPONSOR' and is_new) as new_sponsors,
				       count(*) filter (where status = 'WARNED') as warned,
				       count(*) filter (where status = 'BLOCKED') as blocked,
				       (select count(*) from verification_requests where status = 'PENDING') as pending
				from (select account_type, status, created_at >= :from and created_at < :to as is_new
				      from accounts where email_verified_at is not null) a
				""")
				.param("from", from.atOffset(ZoneOffset.UTC)).param("to", to.atOffset(ZoneOffset.UTC))
				.query((rs, rowNum) -> new AccountFigures(rs.getLong("volunteers"), rs.getLong("sponsors"),
						rs.getLong("new_volunteers"), rs.getLong("new_sponsors"), rs.getLong("warned"),
						rs.getLong("blocked"), rs.getLong("pending")))
				.single();
	}

}

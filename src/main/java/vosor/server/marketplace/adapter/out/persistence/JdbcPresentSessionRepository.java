package vosor.server.marketplace.adapter.out.persistence;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.common.Visibility;
import vosor.server.marketplace.application.port.PresentSessionRepository;

@Component
class JdbcPresentSessionRepository implements PresentSessionRepository {

	private final JdbcClient jdbc;

	JdbcPresentSessionRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean existsActiveWithProposal(long proposalId) {
		return jdbc.sql("""
				select exists (select 1 from present_sessions where proposal_id = ? and status in ('PENDING', 'LIVE'))
				""").param(proposalId).query(Boolean.class).single();
	}

	@Override
	public boolean existsActiveWithPackage(long packageId) {
		return jdbc.sql("""
				select exists (select 1 from present_session_packages sp
				               join present_sessions s on s.id = sp.present_session_id
				               where sp.package_id = ? and s.status in ('PENDING', 'LIVE'))
				""").param(packageId).query(Boolean.class).single();
	}

	@Override
	public Optional<LiveSession> findLive(long presentSessionId) {
		return jdbc.sql("""
				select owner_account_id, visibility from present_sessions
				where id = ? and status = 'LIVE' and deleted_at is null
				""").param(presentSessionId)
				.query((rs, row) -> new LiveSession(rs.getLong("owner_account_id"),
						Visibility.valueOf(rs.getString("visibility"))))
				.optional();
	}

}

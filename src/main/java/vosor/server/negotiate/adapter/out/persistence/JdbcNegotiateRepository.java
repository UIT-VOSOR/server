package vosor.server.negotiate.adapter.out.persistence;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.negotiate.NegotiateParties;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.ChatChannel.NegotiateSummary;
import vosor.server.negotiate.application.port.NegotiateRepository;

@Component
class JdbcNegotiateRepository implements NegotiateRepository {

	private final JdbcClient jdbc;

	JdbcNegotiateRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<NegotiateStatus> findStatus(long proposalId, long sponsorPortfolioId) {
		return jdbc.sql("select status from negotiates where proposal_id = ? and sponsor_portfolio_id = ?")
				.params(proposalId, sponsorPortfolioId).query(String.class).optional()
				.map(NegotiateStatus::valueOf);
	}

	@Override
	public Optional<NegotiateSummary> findByConversation(long conversationId) {
		return jdbc.sql("select id, proposal_id, status from negotiates where conversation_id = ?")
				.param(conversationId)
				.query((rs, rowNum) -> new NegotiateSummary(rs.getLong("id"), rs.getLong("proposal_id"),
						NegotiateStatus.valueOf(rs.getString("status"))))
				.optional();
	}

	@Override
	public boolean existsPendingWithProposal(long proposalId) {
		return jdbc.sql("select exists (select 1 from negotiates where proposal_id = ? and status = 'PENDING')")
				.param(proposalId).query(Boolean.class).single();
	}

	@Override
	public boolean existsPendingWithPackage(long packageId) {
		return jdbc.sql("""
				select exists (select 1 from negotiate_packages np join negotiates n on n.id = np.negotiate_id
				               where np.package_id = ? and n.status = 'PENDING')
				""").param(packageId).query(Boolean.class).single();
	}

	@Override
	public long create(NegotiateParties parties) {
		long conversationId = jdbc.sql("insert into conversations (type) values ('NEGOTIATE') returning id")
				.query(Long.class).single();
		jdbc.sql("insert into conversation_participants (conversation_id, account_id) values (?, ?), (?, ?)")
				.params(conversationId, parties.volunteerAccountId(), conversationId, parties.sponsorAccountId())
				.update();
		return jdbc.sql("""
				insert into negotiates (conversation_id, proposal_id, volunteer_portfolio_id, sponsor_portfolio_id)
				values (?, ?, ?, ?) returning id
				""")
				.params(conversationId, parties.proposalId(), parties.volunteerPortfolioId(),
						parties.sponsorPortfolioId())
				.query(Long.class).single();
	}

}

package vosor.server.negotiate.adapter.out.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.negotiate.application.port.ConversationRepository;

@Component
class JdbcConversationRepository implements ConversationRepository {

	private final JdbcClient jdbc;

	JdbcConversationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean isParticipant(long conversationId, long accountId) {
		return jdbc.sql("""
				select exists (select 1 from conversation_participants where conversation_id = ? and account_id = ?)
				""").params(conversationId, accountId).query(Boolean.class).single();
	}

}

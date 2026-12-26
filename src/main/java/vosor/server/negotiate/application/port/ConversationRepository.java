package vosor.server.negotiate.application.port;

public interface ConversationRepository {

	boolean isParticipant(long conversationId, long accountId);

}

package vosor.server.negotiate.application;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.TopicAccess;
import vosor.server.common.UserRole;
import vosor.server.negotiate.application.port.ConversationRepository;

/** {@code /topic/conversations/{id}}: chỉ hai thành viên của cuộc hội thoại (UC23). */
@Component
class ConversationTopicAccess implements TopicAccess {

	private final ConversationRepository conversations;

	ConversationTopicAccess(ConversationRepository conversations) {
		this.conversations = conversations;
	}

	@Override
	public String topic() {
		return "conversations";
	}

	@Override
	public boolean canSubscribe(long conversationId, @Nullable AuthenticatedUser user) {
		// Id của Quản trị viên có thể trùng id tài khoản của một thành viên
		return user != null && user.role() != UserRole.ADMIN && conversations.isParticipant(conversationId, user.id());
	}

}

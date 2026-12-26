package vosor.server.negotiate.application.port;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.negotiate.application.ChatChannel;
import vosor.server.negotiate.application.MessageData;
import vosor.server.negotiate.application.PartnerActivity;

public interface ConversationRepository {

	boolean isParticipant(long conversationId, long accountId);

	/** Tạo kênh Standard nếu hai tổ chức chưa có; hai bên cùng mở một lúc vẫn chỉ có một kênh (BR24). */
	void openStandard(long accountId, long partnerAccountId);

	/** Hoạt động gần nhất trước. Kênh Standard chưa có tin nhắn nào thì chưa tính. */
	CursorPage<PartnerActivity> findPartners(long accountId, CursorPageRequest page);

	/** Mọi hội thoại với các đối tác này, mới tạo trước. */
	List<ChatChannel> findChannels(long accountId, Collection<Long> partnerAccountIds);

	/**
	 * Khóa hội thoại tới hết giao dịch, để gửi tin và đánh dấu đã đọc không xen vào nhau.
	 *
	 * @return id tài khoản của đối tác; rỗng nếu tổ chức không phải thành viên
	 */
	Optional<Long> lock(long conversationId, long accountId);

	/** Gọi sau {@link #lock}. */
	boolean hasUnread(long conversationId, long accountId);

	/** Gọi sau {@link #lock}. {@code sent_at} luôn lớn hơn mọi tin trước đó của hội thoại. */
	MessageData addMessage(long conversationId, long senderAccountId, String content);

	/** Gọi sau {@link #lock}. Mọi tin hiện có thành đã đọc. */
	void markRead(long conversationId, long accountId);

	Optional<MessageData> findMessage(long messageId);

	/** Mới nhất trước. */
	CursorPage<MessageData> findMessages(long conversationId, CursorPageRequest page);

}

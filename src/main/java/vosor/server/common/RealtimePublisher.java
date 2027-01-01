package vosor.server.common;

/** Gửi dữ liệu tới client đang kết nối STOMP. Chỉ gọi sau khi giao dịch đã commit. */
public interface RealtimePublisher {

	/**
	 * Gửi tới mọi kết nối đang nghe {@code /topic/{topic}/{id}}.
	 *
	 * @param topic tên đã khai báo ở {@link TopicAccess#topic()}
	 */
	void sendToTopic(String topic, long id, Object payload);

	/**
	 * Gửi thông báo tới mọi kết nối của tài khoản tổ chức đang nghe {@code /user/queue/notifications}. Không có kết nối
	 * nào thì bỏ qua: client đồng bộ bù qua REST khi kết nối lại.
	 */
	void sendNotification(long accountId, Object notification);

}

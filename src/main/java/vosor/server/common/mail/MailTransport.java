package vosor.server.common.mail;

/** Chuyển một email đã dựng xong tới người nhận; lỗi thì ném {@link EmailDeliveryException}. */
interface MailTransport {

	void deliver(String to, RenderedEmail email);

}

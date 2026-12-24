package vosor.server.common.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import vosor.server.common.EmailMessage;
import vosor.server.common.EmailSender;

class DefaultEmailSender implements EmailSender {

	private static final Logger log = LoggerFactory.getLogger(DefaultEmailSender.class);

	private final EmailRenderer renderer;

	private final MailTransport transport;

	DefaultEmailSender(EmailRenderer renderer, MailTransport transport) {
		this.renderer = renderer;
		this.transport = transport;
	}

	@Override
	public void send(EmailMessage message) {
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("Không gửi email trong giao dịch CSDL; dùng listener với "
					+ "@ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)");
		}
		transport.deliver(message.to(), renderer.render(message));
		String type = message.getClass().getSimpleName();
		log.atInfo().addKeyValue("event", "email_sent").addKeyValue("email_type", type).log("Đã gửi email {}", type);
	}

}

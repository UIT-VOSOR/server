package vosor.server.common.mail;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Gửi qua SMTP của Resend. */
class SmtpMailTransport implements MailTransport {

	static final String SENDER_NAME = "VOSOR";

	private final JavaMailSender mailSender;

	private final String from;

	SmtpMailTransport(JavaMailSender mailSender, String from) {
		this.mailSender = mailSender;
		this.from = from;
	}

	@Override
	public void deliver(String to, RenderedEmail email) {
		try {
			MimeMessage message = mailSender.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
			helper.setFrom(from, SENDER_NAME);
			helper.setTo(to);
			helper.setSubject(email.subject());
			helper.setText(email.text(), email.html());
			// Để hộp thư của người nhận không trả lời tự động
			message.setHeader("Auto-Submitted", "auto-generated");
			mailSender.send(message);
		}
		catch (MailException | MessagingException | UnsupportedEncodingException ex) {
			throw new EmailDeliveryException(ex);
		}
	}

}

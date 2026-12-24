package vosor.server.common.mail;

import java.io.ByteArrayOutputStream;
import java.util.Properties;

import jakarta.mail.SendFailedException;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SmtpMailTransportTests {

	final JavaMailSender mailSender = mock();

	final SmtpMailTransport transport = new SmtpMailTransport(mailSender, "noreply@example.com");

	final RenderedEmail email = new RenderedEmail("Tiêu đề", "nội dung", "<p>nội dung</p>");

	@BeforeEach
	void createMessages() {
		given(mailSender.createMimeMessage())
				.willAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
	}

	@Test
	void sendsTextAndHtmlFromVosor() throws Exception {
		transport.deliver("a@example.com", email);

		ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.captor();
		verify(mailSender).send(captor.capture());
		MimeMessage message = captor.getValue();
		message.saveChanges();
		assertThat(message.getFrom()).containsExactly(new InternetAddress("noreply@example.com", "VOSOR"));
		assertThat(message.getAllRecipients()).containsExactly(new InternetAddress("a@example.com"));
		assertThat(message.getSubject()).isEqualTo("Tiêu đề");
		ByteArrayOutputStream raw = new ByteArrayOutputStream();
		message.writeTo(raw);
		assertThat(raw.toString().replace("; ", ";")).contains("text/plain;charset=UTF-8", "text/html;charset=UTF-8",
				"Auto-Submitted: auto-generated");
	}

	/** Người dùng không chèn thêm được người nhận hay header qua ô email. */
	@Test
	void rejectsMoreThanOneRecipientOrHeaderInjection() {
		for (String to : new String[] { "a@example.com, b@example.com", "a@example.com\r\nBcc: b@example.com" }) {
			assertThatExceptionOfType(EmailDeliveryException.class).isThrownBy(() -> transport.deliver(to, email));
		}
		verify(mailSender, never()).send(any(MimeMessage.class));
	}

	@Test
	void failureDoesNotExposeRecipient() {
		willThrow(new MailSendException("x", new SendFailedException("550 <a@example.com> not allowed")))
				.given(mailSender).send(any(MimeMessage.class));

		assertThatExceptionOfType(EmailDeliveryException.class)
				.isThrownBy(() -> transport.deliver("a@example.com", email))
				.withMessageContaining("550").withNoCause()
				.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("a@example.com"));
	}

}

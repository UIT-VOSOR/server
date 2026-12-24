package vosor.server.common.mail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import vosor.server.common.EmailMessage.EmailVerification;
import vosor.server.common.EmailSender;

import static org.assertj.core.api.Assertions.assertThat;

/** Nạp {@code application.yaml} và {@code application-dev.yaml} thật. */
class MailConfigTests {

	final ApplicationContextRunner context = new ApplicationContextRunner()
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
			.withUserConfiguration(MailConfig.class);

	@Test
	void devWritesToFileByDefault() {
		context.run(ctx -> assertThat(ctx).getBean(MailTransport.class).isInstanceOf(FileMailTransport.class));
	}

	@Test
	void smtpWithoutHostFailsAtStartup() {
		context.withPropertyValues("vosor.mail.delivery=smtp", "spring.mail.host=")
				.run(ctx -> assertThat(ctx).getFailure().rootCause().hasMessageContaining("MAIL_HOST"));
	}

	/**
	 * Gửi thật qua Resend, chỉ khi có biến môi trường {@code MAIL_*} (xem CLAUDE.md). Người nhận là địa chỉ thử nghiệm
	 * của Resend, không tới hộp thư của ai.
	 */
	@Test
	@EnabledIfEnvironmentVariable(named = "MAIL_HOST", matches = ".+")
	void sendsThroughRealSmtpServer() {
		context.withPropertyValues("vosor.mail.delivery=smtp").run(ctx -> ctx.getBean(EmailSender.class)
				.send(new EmailVerification("delivered@resend.dev", "token-thu-nghiem")));
	}

}

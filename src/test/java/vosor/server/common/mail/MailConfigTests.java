package vosor.server.common.mail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import vosor.server.common.EmailMessage.EmailVerification;
import vosor.server.common.EmailSender;

import static org.assertj.core.api.Assertions.assertThat;

/** Nạp {@code application.yaml} và {@code application-dev.yaml} thật. */
class MailConfigTests {

	final ApplicationContextRunner context = new ApplicationContextRunner()
			.withInitializer(new ConfigDataApplicationContextInitializer())
			.withUserConfiguration(MailConfig.class);

	@Test
	void devWritesToFileByDefault() {
		context.run(ctx -> assertThat(ctx).getBean(MailTransport.class).isInstanceOf(FileMailTransport.class));
	}

	@Test
	void resendWithoutApiKeyFailsAtStartup() {
		context.withPropertyValues("vosor.mail.delivery=resend", "vosor.mail.resend-api-key=")
				.run(ctx -> assertThat(ctx).getFailure().rootCause().hasMessageContaining("RESEND_API_KEY"));
	}

	/**
	 * Gửi thật qua Resend, chỉ khi có biến môi trường {@code RESEND_API_KEY} (xem CLAUDE.md). Người nhận là địa chỉ thử nghiệm
	 * của Resend, không tới hộp thư của ai.
	 */
	@Test
	@EnabledIfEnvironmentVariable(named = "RESEND_API_KEY", matches = ".+")
	void sendsThroughRealResendApi() {
		context.withPropertyValues("vosor.mail.delivery=resend").run(ctx -> ctx.getBean(EmailSender.class)
				.send(new EmailVerification("delivered@resend.dev", "token-thu-nghiem")));
	}

}

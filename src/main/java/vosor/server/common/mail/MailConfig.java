package vosor.server.common.mail;

import java.nio.file.Path;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.Assert;

import vosor.server.common.EmailSender;

/** Email hệ thống: nội dung ở {@link EmailRenderer}, nhà cung cấp là Resend qua HTTPS API. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailProperties.class)
class MailConfig {

	private static final String RESEND_URL = "https://api.resend.com";

	@Bean
	MailTransport mailTransport(MailProperties properties) {
		return switch (properties.delivery()) {
			case RESEND -> {
				String apiKey = properties.resendApiKey();
				Assert.hasText(apiKey, "Thiếu API key của Resend (RESEND_API_KEY)");
				yield new ResendMailTransport(RESEND_URL, apiKey, properties.from());
			}
			case FILE -> new FileMailTransport(Path.of(System.getProperty("java.io.tmpdir"), "vosor-mail"));
		};
	}

	@Bean
	EmailSender emailSender(MailProperties properties, MailTransport transport) {
		return new DefaultEmailSender(new EmailRenderer(properties), transport);
	}

}

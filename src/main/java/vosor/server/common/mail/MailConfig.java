package vosor.server.common.mail;

import java.nio.file.Path;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.util.Assert;

import vosor.server.common.EmailSender;

/** Email hệ thống: nội dung ở {@link EmailRenderer}, nhà cung cấp là Resend qua SMTP. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailProperties.class)
class MailConfig {

	@Bean
	MailTransport mailTransport(MailProperties properties, ObjectProvider<JavaMailSender> mailSender,
			@Value("${spring.mail.host:}") String host) {
		return switch (properties.delivery()) {
			case SMTP -> {
				Assert.hasText(host, "Thiếu máy chủ SMTP (MAIL_HOST)");
				yield new SmtpMailTransport(mailSender.getObject(), properties.from());
			}
			case FILE -> new FileMailTransport(Path.of(System.getProperty("java.io.tmpdir"), "vosor-mail"));
		};
	}

	@Bean
	EmailSender emailSender(MailProperties properties, MailTransport transport) {
		return new DefaultEmailSender(new EmailRenderer(properties), transport);
	}

}

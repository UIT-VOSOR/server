package vosor.server.common.mail;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/**
 * Cấu hình email ({@code vosor.mail.*}); kết nối SMTP nằm ở {@code spring.mail.*}.
 *
 * @param delivery cách chuyển email
 * @param from địa chỉ gửi, thuộc tên miền đã xác thực với nhà cung cấp
 * @param webBaseUrl địa chỉ Web mà link trong email trỏ tới, ví dụ {@code https://vosor.brakenull.dev}
 */
@ConfigurationProperties("vosor.mail")
record MailProperties(Delivery delivery, String from, URI webBaseUrl) {

	MailProperties {
		Assert.notNull(delivery, "Thiếu vosor.mail.delivery");
		Assert.hasText(from, "Thiếu địa chỉ gửi email (MAIL_FROM)");
		Assert.isTrue(webBaseUrl != null && webBaseUrl.isAbsolute(), "Thiếu địa chỉ Web cho link trong email (WEB_BASE_URL)");
	}

	enum Delivery {

		/** Gửi thật qua SMTP. */
		SMTP,

		/** Ghi ra file HTML để xem khi phát triển, không gửi đi đâu. */
		FILE

	}

}

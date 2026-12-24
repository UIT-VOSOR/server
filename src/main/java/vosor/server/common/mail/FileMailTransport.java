package vosor.server.common.mail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bản giả cho dev: ghi email ra file HTML để mở bằng trình duyệt. Log chỉ có đường dẫn file, vì nội dung chứa token.
 */
class FileMailTransport implements MailTransport {

	private static final Logger log = LoggerFactory.getLogger(FileMailTransport.class);

	private final Path directory;

	FileMailTransport(Path directory) {
		this.directory = directory;
	}

	@Override
	public void deliver(String to, RenderedEmail email) {
		try {
			Files.createDirectories(directory);
			Path file = Files.createTempFile(directory, "email-", ".html");
			Files.writeString(file, email.html());
			log.info("Email không được gửi thật (MAIL_DELIVERY=file), xem tại {}", file);
		}
		catch (IOException ex) {
			throw new EmailDeliveryException(ex);
		}
	}

}

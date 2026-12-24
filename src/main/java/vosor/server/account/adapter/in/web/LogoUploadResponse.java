package vosor.server.account.adapter.in.web;

import java.net.URI;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import vosor.server.common.FileStorage.UploadTicket;

record LogoUploadResponse(
		@Schema(description = "Gửi lại ở PUT /me/portfolio/logo sau khi tải xong") String uploadKey,
		@Schema(description = "Đích của request PUT chứa file") URI url,
		@Schema(description = "Giá trị bắt buộc của header Content-Type khi tải") String contentType,
		Instant expiresAt) {

	static LogoUploadResponse of(UploadTicket ticket) {
		return new LogoUploadResponse(ticket.uploadKey(), ticket.url(), ticket.contentType(), ticket.expiresAt());
	}

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "LogoUploadResponse[uploadKey=%s]".formatted(uploadKey);
	}

}

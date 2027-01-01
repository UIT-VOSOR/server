package vosor.server.postreport.adapter.in.web;

import java.net.URI;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import vosor.server.common.FileStorage.UploadTicket;

record EvidenceUploadResponse(
		@Schema(description = "Gửi lại ở POST /negotiates/{negotiateId}/post-report/evidences") String uploadKey,
		@Schema(description = "Đích của request PUT chứa file") URI url,
		@Schema(description = "Giá trị bắt buộc của header Content-Type khi tải") String contentType,
		Instant expiresAt) {

	static EvidenceUploadResponse of(UploadTicket ticket) {
		return new EvidenceUploadResponse(ticket.uploadKey(), ticket.url(), ticket.contentType(),
				ticket.expiresAt());
	}

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "EvidenceUploadResponse[uploadKey=%s]".formatted(uploadKey);
	}

}

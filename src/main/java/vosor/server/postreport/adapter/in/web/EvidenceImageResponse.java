package vosor.server.postreport.adapter.in.web;

import java.net.URI;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.postreport.application.PostReportDetails;

record EvidenceImageResponse(long id,
		@Schema(description = "URL tạm thời của ảnh, hạn 5 phút; không lưu lại") URI url, @Nullable String caption) {

	static EvidenceImageResponse of(PostReportDetails.Image image) {
		return new EvidenceImageResponse(image.id(), image.url(), image.caption());
	}

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "EvidenceImageResponse[id=%d]".formatted(id);
	}

}

package vosor.server.marketplace.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.marketplace.RequestDirection;
import vosor.server.marketplace.application.SentRequest;

record SentRequestResponse(
		long requestId,
		RequestDirection direction,
		@Schema(description = "Đã ghép đôi ngay khi gửi") boolean matched,
		@Schema(description = "Negotiate vừa mở, chỉ có khi đã ghép đôi") @Nullable Long negotiateId) {

	static SentRequestResponse of(SentRequest sent) {
		return new SentRequestResponse(sent.requestId(), sent.direction(), sent.negotiateId() != null,
				sent.negotiateId());
	}

}

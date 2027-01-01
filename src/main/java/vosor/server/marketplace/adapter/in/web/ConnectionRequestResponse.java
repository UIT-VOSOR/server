package vosor.server.marketplace.adapter.in.web;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.marketplace.RequestDirection;
import vosor.server.marketplace.application.RequestDetails;

record ConnectionRequestResponse(
		long id,
		RequestDirection direction,
		@Schema(description = "Bên còn lại của yêu cầu") OrganizationResponse partner,
		ProposalResponse proposal,
		@Schema(description = "Các Package kèm Interest để tham khảo; rỗng với Apply") List<PackageResponse> packages,
		@Schema(description = "Bài đăng mà yêu cầu được gửi qua; bài có thể đã bị xóa") @Nullable Long sourcePostId,
		@Schema(description = "Phiên Present mà yêu cầu được gửi qua") @Nullable Long sourcePresentSessionId,
		Instant createdAt) {

	static ConnectionRequestResponse of(RequestDetails request) {
		return new ConnectionRequestResponse(request.id(), request.direction(),
				OrganizationResponse.of(request.partner()), ProposalResponse.of(request.proposal()),
				request.packages().stream().map(PackageResponse::of).toList(), request.sourcePostId(),
				request.sourcePresentSessionId(), request.createdAt());
	}

}

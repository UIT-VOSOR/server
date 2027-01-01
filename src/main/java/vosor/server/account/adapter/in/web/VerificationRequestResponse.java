package vosor.server.account.adapter.in.web;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.VerificationStatus;
import vosor.server.account.application.VerificationRequestDetails;

record VerificationRequestResponse(
		long id,
		@Schema(description = "Id tổ chức, dùng để mở portfolio") long accountId,
		@Schema(description = "Email đăng nhập của tổ chức") String email,
		@Schema(description = "Nội dung tổ chức gửi kèm") @Nullable String message,
		VerificationStatus status,
		@Schema(description = "Lý do, chỉ có khi status = DENIED") @Nullable String denyReason,
		Instant createdAt,
		@Nullable Instant reviewedAt) {

	static VerificationRequestResponse of(VerificationRequestDetails request) {
		return new VerificationRequestResponse(request.id(), request.accountId(), request.email(), request.message(),
				request.status(), request.denyReason(), request.createdAt(), request.reviewedAt());
	}

}

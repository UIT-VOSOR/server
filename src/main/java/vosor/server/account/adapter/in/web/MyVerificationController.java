package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.VerificationService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;

@RestController
@RequestMapping(ApiPaths.V1 + "/me/verification-requests")
@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
@Tag(name = "Yêu cầu xác minh", description = "Tổ chức gửi yêu cầu gắn tick xanh Verified (UC05)")
class MyVerificationController {

	private final VerificationService verification;

	MyVerificationController(VerificationService verification) {
		this.verification = verification;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Gửi yêu cầu xác minh", description = """
			Mỗi lúc chỉ có một yêu cầu chờ duyệt. Mã lỗi: ALREADY_VERIFIED, VERIFICATION_PENDING (409).""")
	VerificationRequestResponse submit(@AuthenticationPrincipal AuthenticatedUser user,
			@RequestBody SubmitVerificationRequest request) {
		return VerificationRequestResponse.of(verification.submit(user.id(), request.message()));
	}

	@GetMapping("/latest")
	@Operation(summary = "Yêu cầu xác minh gần nhất", description = """
			Trạng thái và lý do từ chối (nếu có) của yêu cầu gần nhất; 204 nếu chưa gửi lần nào.""")
	ResponseEntity<VerificationRequestResponse> latest(@AuthenticationPrincipal AuthenticatedUser user) {
		return verification.findLatest(user.id()).map(VerificationRequestResponse::of).map(ResponseEntity::ok)
				.orElseGet(() -> ResponseEntity.noContent().build());
	}

}

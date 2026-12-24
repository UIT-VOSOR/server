package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.VerificationService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;

@RestController
@RequestMapping(ApiPaths.ADMIN_V1 + "/verification-requests")
@Tag(name = "Duyệt xác minh", description = "Quản trị viên duyệt yêu cầu gắn tick xanh Verified (UC39)")
class AdminVerificationController {

	private final VerificationService verification;

	AdminVerificationController(VerificationService verification) {
		this.verification = verification;
	}

	@GetMapping
	@Operation(summary = "Danh sách yêu cầu chờ duyệt", description = "Mặc định yêu cầu gửi trước xếp trước.")
	Page<VerificationRequestResponse> list(
			@ParameterObject @PageableDefault(size = 20, sort = { "createdAt", "id" }) Pageable pageable) {
		return verification.listPending(pageable).map(VerificationRequestResponse::of);
	}

	@GetMapping("/{id}")
	@Operation(summary = "Chi tiết yêu cầu xác minh", description = "Mã lỗi: NOT_FOUND (404).")
	VerificationRequestResponse get(@PathVariable long id) {
		return VerificationRequestResponse.of(verification.get(id));
	}

	@PostMapping("/{id}/accept")
	@Operation(summary = "Chấp nhận yêu cầu", description = """
			Gắn tick xanh cho tổ chức. Mã lỗi: NOT_FOUND (404), VERIFICATION_ALREADY_REVIEWED (409).""")
	VerificationRequestResponse accept(@PathVariable long id, @AuthenticationPrincipal AuthenticatedUser admin) {
		return VerificationRequestResponse.of(verification.accept(id, admin.id()));
	}

	@PostMapping("/{id}/deny")
	@Operation(summary = "Từ chối yêu cầu", description = """
			Bắt buộc có lý do. Mã lỗi: VALIDATION_FAILED (400), NOT_FOUND (404), VERIFICATION_ALREADY_REVIEWED (409).""")
	VerificationRequestResponse deny(@PathVariable long id, @AuthenticationPrincipal AuthenticatedUser admin,
			@Valid @RequestBody DenyVerificationRequest request) {
		return VerificationRequestResponse.of(verification.deny(id, admin.id(), request.reason()));
	}

}

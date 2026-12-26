package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.ContractService;
import vosor.server.negotiate.application.NegotiateService;

@RestController
@RequestMapping(ApiPaths.V1)
@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
@Tag(name = "Negotiate", description = "Lịch sử tài trợ, lựa chọn của hai bên, hạn hoàn tất, hợp đồng bản mềm")
class NegotiateController {

	private static final String PENDING_RULES = """
			Chỉ khi Negotiate đang Pending. Đối tác nhận thông báo dẫn tới Negotiate, client gọi lại GET \
			/negotiates/{negotiateId} để cập nhật. Mã lỗi chung: NOT_FOUND (404, không phải một bên của Negotiate), \
			NEGOTIATE_NOT_PENDING (409).\s""";

	private final NegotiateService negotiates;

	private final ContractService contracts;

	NegotiateController(NegotiateService negotiates, ContractService contracts) {
		this.negotiates = negotiates;
		this.contracts = contracts;
	}

	@GetMapping("/me/negotiates")
	@Operation(summary = "Lịch sử tài trợ (UC31)", description = """
			Các Negotiate của tổ chức đang đăng nhập, mới mở trước, kèm checklist và trạng thái thanh toán. Mã lỗi: \
			INVALID_CURSOR (400).""")
	CursorPage<NegotiateResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
			@Parameter(description = "Bỏ trống để lấy mọi trạng thái") @RequestParam(required = false)
			@Nullable NegotiateStatus status, CursorPageRequest page) {
		return negotiates.list(user, status, page).map(NegotiateResponse::of);
	}

	@GetMapping("/negotiates/{negotiateId}")
	@Operation(summary = "Chi tiết Negotiate", description = """
			Chỉ hai bên của Negotiate xem được. Mã lỗi: NOT_FOUND (404).""")
	NegotiateResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId) {
		return NegotiateResponse.of(negotiates.get(user, negotiateId));
	}

	@PutMapping("/negotiates/{negotiateId}/cancel-choice")
	@Operation(summary = "Chọn Hủy hoặc bỏ chọn (UC42)", description = """
			Hai bên cùng chọn Hủy thì Negotiate chuyển Cancel ngay, không cần lý do; cặp Proposal–Sponsor không bao giờ \
			ghép lại được (BR32).\s""" + PENDING_RULES + "Riêng: VALIDATION_FAILED (400).")
	NegotiateResponse chooseCancel(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId,
			@Valid @RequestBody CancelChoiceRequest request) {
		return NegotiateResponse.of(negotiates.chooseCancel(user, negotiateId, request.selected()));
	}

	@PutMapping("/negotiates/{negotiateId}/completion-deadline")
	@PreAuthorize("hasRole('SPONSOR')")
	@Operation(summary = "Đặt hạn hoàn tất (UC50)", description = """
			Chỉ Sponsor của Negotiate; đây cũng là hạn Post-report (BR18).\s""" + PENDING_RULES + """
			Riêng: VALIDATION_FAILED, INVALID_COMPLETION_DEADLINE (400, không sau ngày hiện tại).""")
	NegotiateResponse setCompletionDeadline(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody CompletionDeadlineRequest request) {
		return NegotiateResponse
				.of(negotiates.setCompletionDeadline(user, negotiateId, request.completionDeadline()));
	}

	@PostMapping("/negotiates/{negotiateId}/contract-uploads")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Xin URL tải hợp đồng bản mềm lên (UC54)", description = """
			Trả về URL hạn 10 phút. Client gửi file bằng PUT tới URL đó, rồi gọi PUT /negotiates/{negotiateId}/contract. \
			Mã lỗi: INVALID_FILE (400, không phải PDF/DOCX hoặc lớn hơn 10MB), NOT_FOUND (404), NEGOTIATE_NOT_PENDING \
			(409).""")
	ContractUploadResponse createContractUpload(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody ContractUploadRequest request) {
		return ContractUploadResponse
				.of(contracts.createUpload(user, negotiateId, request.contentType(), request.size()));
	}

	@PutMapping("/negotiates/{negotiateId}/contract")
	@Operation(summary = "Lưu hợp đồng bản mềm vừa tải lên (UC54)", description = """
			Thay bản trước, chỉ giữ bản mới nhất (BR27); lựa chọn Ký/Hủy của hai bên giữ nguyên.\s""" + PENDING_RULES
			+ "Riêng: VALIDATION_FAILED, UPLOAD_NOT_FOUND, INVALID_FILE (400).")
	NegotiateResponse replaceContract(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody ReplaceContractRequest request) {
		contracts.replace(user, negotiateId, request.uploadKey(), request.fileName());
		return NegotiateResponse.of(negotiates.get(user, negotiateId));
	}

	@GetMapping("/negotiates/{negotiateId}/contract")
	@Operation(summary = "Lấy URL tải hợp đồng bản mềm về", description = """
			Hai bên tải được ở mọi trạng thái của Negotiate. Mã lỗi: NOT_FOUND (404, không phải một bên hoặc chưa có hợp \
			đồng).""")
	ContractDownloadResponse downloadContract(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId) {
		return new ContractDownloadResponse(contracts.createDownloadUrl(user, negotiateId));
	}

}

package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import vosor.server.negotiate.application.ChecklistService;
import vosor.server.negotiate.application.ContractService;
import vosor.server.negotiate.application.NegotiateService;
import vosor.server.negotiate.application.PackageSelectionService;

@RestController
@RequestMapping(ApiPaths.V1)
@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
@Tag(name = "Negotiate", description = "Lịch sử tài trợ, lựa chọn của hai bên, hạn, hợp đồng, Package, checklist")
class NegotiateController {

	private static final String PENDING_RULES = """
			Chỉ khi Negotiate đang Pending. Đối tác nhận thông báo dẫn tới Negotiate, client gọi lại GET \
			/negotiates/{negotiateId} để cập nhật. Mã lỗi chung: NOT_FOUND (404, không phải một bên của Negotiate), \
			NEGOTIATE_NOT_PENDING (409).\s""";

	private static final String CHECKLIST_RULES = """
			Hai bên dùng được khi Negotiate Pending hoặc Signed, tới khi checklist được tick đủ. Khi còn Pending, lựa \
			chọn Ký đang có bị hoàn tác. Mã lỗi chung: VALIDATION_FAILED, CHECKLIST_VALUE_MISMATCH (400), NOT_FOUND \
			(404), NEGOTIATE_CLOSED, CHECKLIST_LOCKED (409).\s""";

	private final NegotiateService negotiates;

	private final ContractService contracts;

	private final ChecklistService checklists;

	private final PackageSelectionService packages;

	NegotiateController(NegotiateService negotiates, ContractService contracts, ChecklistService checklists,
			PackageSelectionService packages) {
		this.negotiates = negotiates;
		this.checklists = checklists;
		this.packages = packages;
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
			@Valid @RequestBody ChoiceRequest request) {
		return NegotiateResponse.of(negotiates.chooseCancel(user, negotiateId, request.selected()));
	}

	@PutMapping("/negotiates/{negotiateId}/sign-choice")
	@Operation(summary = "Chọn Ký hoặc bỏ chọn (UC55)", description = """
			Chọn sau khi đã ký hợp đồng bên ngoài. Hai bên cùng chọn Ký thì Negotiate chuyển Signed ngay. Khi đối tác đã \
			chọn Ký, phải có hạn hoàn tất chưa qua và ít nhất một mục checklist; thiếu thì lần chọn này bị từ chối, \
			không đổi gì. Đổi hạn hoàn tất hoặc checklist khi còn Pending làm lựa chọn Ký đang có bị hoàn tác (BR28).\s\
			""" + PENDING_RULES + "Riêng: VALIDATION_FAILED (400), SIGN_CONDITIONS_NOT_MET (409).")
	NegotiateResponse chooseSign(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId,
			@Valid @RequestBody ChoiceRequest request) {
		return NegotiateResponse.of(negotiates.chooseSign(user, negotiateId, request.selected()));
	}

	@PutMapping("/negotiates/{negotiateId}/completion-deadline")
	@PreAuthorize("hasRole('SPONSOR')")
	@Operation(summary = "Đặt hạn hoàn tất (UC50)", description = """
			Chỉ Sponsor của Negotiate; đây cũng là hạn Post-report (BR18). Đổi hạn thì hoàn tác lựa chọn Ký đang có.\s""" + PENDING_RULES + """
			Riêng: VALIDATION_FAILED, INVALID_COMPLETION_DEADLINE (400, không sau ngày hiện tại).""")
	NegotiateResponse setCompletionDeadline(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody CompletionDeadlineRequest request) {
		return NegotiateResponse
				.of(negotiates.setCompletionDeadline(user, negotiateId, request.completionDeadline()));
	}

	@PutMapping("/negotiates/{negotiateId}/payment-recipient")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@Operation(summary = "Điền người đại diện nhận tiền (UC45)", description = """
			Chỉ Volunteer của Negotiate; sửa được khi Pending hoặc Signed. Đơn thanh toán đã tạo giữ thông tin lúc tạo. \
			Mã lỗi: VALIDATION_FAILED (400), NOT_FOUND (404), NEGOTIATE_CLOSED (409).""")
	NegotiateResponse setPaymentRecipient(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody PaymentRecipientRequest request) {
		return NegotiateResponse.of(negotiates.setPaymentRecipient(user, negotiateId, request.toRecipient()));
	}

	@PutMapping("/negotiates/{negotiateId}/packages")
	@Operation(summary = "Chọn các Package áp dụng (UC59)", description = """
			Gửi toàn bộ danh sách; Package không có trong danh sách bị bỏ chọn. Chỉ nhận Package đang Open của Sponsor \
			trong Negotiate. Checklist đang rỗng thì được sinh từ các Package này và lựa chọn Ký đang có bị hoàn tác; \
			checklist đã có mục thì giữ nguyên. Chỉ khi Negotiate đang Pending. Mã lỗi: VALIDATION_FAILED, \
			ATTACHMENT_NOT_FOUND (400), NOT_FOUND (404), ATTACHMENT_NOT_OPEN, NEGOTIATE_NOT_PENDING (409).""")
	NegotiateResponse selectPackages(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId,
			@Valid @RequestBody SelectPackagesRequest request) {
		packages.select(user, negotiateId, request.packageIds());
		return NegotiateResponse.of(negotiates.get(user, negotiateId));
	}

	@PostMapping("/negotiates/{negotiateId}/checklist-items")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Thêm mục checklist (UC56)", description = CHECKLIST_RULES)
	NegotiateResponse addChecklistItem(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody ChecklistItemRequest request) {
		checklists.add(user, negotiateId, request.toContent());
		return NegotiateResponse.of(negotiates.get(user, negotiateId));
	}

	@PutMapping("/negotiates/{negotiateId}/checklist-items/{itemId}")
	@Operation(summary = "Sửa mục checklist (UC56)", description = "Thay toàn bộ nội dung, trừ loại mục. "
			+ CHECKLIST_RULES + "Riêng: CHECKLIST_TYPE_FIXED (400), CHECKLIST_ITEM_IN_PAYMENT (409).")
	NegotiateResponse updateChecklistItem(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @PathVariable long itemId,
			@Valid @RequestBody ChecklistItemRequest request) {
		checklists.update(user, negotiateId, itemId, request.toContent());
		return NegotiateResponse.of(negotiates.get(user, negotiateId));
	}

	@PutMapping("/negotiates/{negotiateId}/checklist-items/{itemId}/received")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@Operation(summary = "Tick hoặc bỏ tick hiện vật đã nhận (UC41)", description = """
			Chỉ Volunteer của Negotiate đang Signed. Khoản hiện kim do hệ thống tự tick khi thanh toán thành công. Tick \
			đủ mọi mục thì checklist bị khóa, không bỏ tick được nữa. Mã lỗi: VALIDATION_FAILED, \
			CHECKLIST_ITEM_NOT_IN_KIND (400), NOT_FOUND (404), NEGOTIATE_NOT_SIGNED, CHECKLIST_LOCKED (409).""")
	NegotiateResponse setChecklistItemReceived(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @PathVariable long itemId, @Valid @RequestBody ReceivedRequest request) {
		checklists.setReceived(user, negotiateId, itemId, request.received());
		return NegotiateResponse.of(negotiates.get(user, negotiateId));
	}

	@DeleteMapping("/negotiates/{negotiateId}/checklist-items/{itemId}")
	@Operation(summary = "Xóa mục checklist (UC56)", description = """
			Trả về Negotiate sau khi xóa; lựa chọn Ký đang có bị hoàn tác.\s""" + PENDING_RULES
			+ "Riêng: CHECKLIST_ITEM_IN_PAYMENT (409).")
	NegotiateResponse removeChecklistItem(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @PathVariable long itemId) {
		checklists.remove(user, negotiateId, itemId);
		return NegotiateResponse.of(negotiates.get(user, negotiateId));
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

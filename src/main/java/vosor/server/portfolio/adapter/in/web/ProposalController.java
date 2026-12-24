package vosor.server.portfolio.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.portfolio.application.ProposalService;

@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Proposal", description = "Chương trình của Volunteer: xem, tạo, sửa, đóng/mở, xóa")
class ProposalController {

	private final ProposalService proposals;

	ProposalController(ProposalService proposals) {
		this.proposals = proposals;
	}

	@GetMapping("/organizations/{accountId}/proposals")
	@SecurityRequirements
	@Operation(summary = "Proposal của một tổ chức", description = """
			Mới nhất trước, gồm cả mục đã Closed (UC06). Không cần đăng nhập. Tổ chức không phải Volunteer thì danh sách \
			rỗng. Mã lỗi: INVALID_CURSOR (400), NOT_FOUND (404, không tồn tại hoặc chưa xác thực email).""")
	CursorPage<ProposalDetailsResponse> list(@PathVariable long accountId, CursorPageRequest page) {
		return proposals.list(accountId, page).map(ProposalDetailsResponse::of);
	}

	@GetMapping("/proposals/{proposalId}")
	@SecurityRequirements
	@Operation(summary = "Xem một Proposal", description = "Không cần đăng nhập. Mã lỗi: NOT_FOUND (404).")
	ProposalDetailsResponse get(@PathVariable long proposalId) {
		return ProposalDetailsResponse.of(proposals.get(proposalId));
	}

	@PostMapping("/proposals")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Tạo Proposal", description = """
			Proposal mới ở trạng thái Open và không tự hiển thị trên Marketplace (UC10). Mã lỗi: VALIDATION_FAILED, \
			INVALID_DATE_RANGE, CUSTOM_FIELD_LABEL_REQUIRED, FIELD_NOT_FOUND (400).""")
	ProposalDetailsResponse create(@AuthenticationPrincipal AuthenticatedUser user,
			@Valid @RequestBody ProposalRequest request) {
		return ProposalDetailsResponse.of(proposals.create(user, request.toContent()));
	}

	@PutMapping("/proposals/{proposalId}")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@Operation(summary = "Sửa Proposal", description = """
			Chủ sở hữu thay toàn bộ nội dung, trạng thái giữ nguyên (UC11). Mã lỗi: như khi tạo, thêm FORBIDDEN \
			(403), NOT_FOUND (404).""")
	ProposalDetailsResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long proposalId,
			@Valid @RequestBody ProposalRequest request) {
		return ProposalDetailsResponse.of(proposals.update(user, proposalId, request.toContent()));
	}

	@PutMapping("/proposals/{proposalId}/status")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@Operation(summary = "Mở hoặc đóng Proposal", description = """
			Không đóng được khi đang gắn với phiên Present Pending, Đang diễn ra hoặc Negotiate Pending (UC52, BR22). \
			Gửi trạng thái hiện tại thì không đổi gì. Mã lỗi: VALIDATION_FAILED (400), FORBIDDEN (403), NOT_FOUND \
			(404), ATTACHMENT_IN_USE (409).""")
	ProposalDetailsResponse changeStatus(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long proposalId,
			@Valid @RequestBody ChangeOpenStatusRequest request) {
		return ProposalDetailsResponse.of(proposals.changeStatus(user, proposalId, request.status()));
	}

	@DeleteMapping("/proposals/{proposalId}")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Xóa Proposal", description = """
			Chỉ xóa được Proposal chưa từng được đính kèm (UC12, BR31). Mã lỗi: FORBIDDEN (403), NOT_FOUND (404), \
			ALREADY_ATTACHED (409).""")
	void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long proposalId) {
		proposals.delete(user, proposalId);
	}

}

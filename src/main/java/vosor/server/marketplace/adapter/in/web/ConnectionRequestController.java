package vosor.server.marketplace.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.marketplace.application.RequestService;

@RestController
@RequestMapping(ApiPaths.V1)
@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
@Tag(name = "Apply/Interest", description = "Gửi, đáp lại, xem và xóa yêu cầu giữa Proposal và Sponsor")
class ConnectionRequestController {

	private static final String SEND_RULES = """
			Gửi lại sẽ thay yêu cầu cũ cùng chiều (BR06). Nếu đã có yêu cầu ngược chiều của cùng cặp Proposal–Sponsor thì \
			ghép đôi và mở Negotiate ngay (BR20). Mã lỗi chung: VALIDATION_FAILED, ATTACHMENT_NOT_FOUND (400), \
			ATTACHMENT_NOT_OPEN, PAIR_ALREADY_MATCHED, PAIR_CANCELLED (409).\s""";

	private static final String POST_RULES = """
			Riêng khi gửi qua bài đăng: INVALID_REQUEST_TARGET (400, sai loại tổ chức đăng bài), NOT_FOUND (404, không \
			xem được bài), POST_NOT_ACCEPTING_REQUESTS (409, bài có phần đính kèm đã Closed).""";

	private static final String REPLY_RULES = """
			Riêng khi đáp lại: NOT_FOUND (404, không phải yêu cầu gửi tới mình), PARTNER_BLOCKED (409). Bài đăng nguồn đã \
			xóa, ẩn hoặc có phần đính kèm Closed thì vẫn đáp lại được.""";

	private final RequestService requests;

	ConnectionRequestController(RequestService requests) {
		this.requests = requests;
	}

	@PostMapping("/posts/{postId}/apply")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Gửi Apply qua bài đăng của Sponsor (UC19)", description = SEND_RULES + POST_RULES)
	SentRequestResponse apply(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long postId,
			@Valid @RequestBody SendApplyRequest request) {
		return SentRequestResponse.of(requests.applyToPost(user, postId, request.proposalId()));
	}

	@PostMapping("/posts/{postId}/interest")
	@PreAuthorize("hasRole('SPONSOR')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Gửi Interest qua bài đăng của Volunteer (UC21)", description = SEND_RULES + POST_RULES)
	SentRequestResponse showInterest(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long postId,
			@Valid @RequestBody SendInterestRequest request) {
		return SentRequestResponse.of(requests.showInterestInPost(user, postId, request.packageIds()));
	}

	@PostMapping("/requests/{requestId}/apply")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Đáp lại Interest bằng Apply (UC19)", description = """
			Không có body: Apply luôn dùng Proposal mà Interest nhắm tới, Proposal này phải đang Open.\s""" + SEND_RULES + REPLY_RULES)
	SentRequestResponse replyWithApply(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long requestId) {
		return SentRequestResponse.of(requests.replyWithApply(user, requestId));
	}

	@PostMapping("/requests/{requestId}/interest")
	@PreAuthorize("hasRole('SPONSOR')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Đáp lại Apply bằng Interest (UC21)", description = SEND_RULES + REPLY_RULES)
	SentRequestResponse replyWithInterest(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long requestId, @Valid @RequestBody SendInterestRequest request) {
		return SentRequestResponse.of(requests.replyWithInterest(user, requestId, request.packageIds()));
	}

	@GetMapping("/me/requests/sent")
	@Operation(summary = "Yêu cầu đã gửi", description = "Chỉ gồm yêu cầu chưa ghép đôi, mới nhất trước (UC60).")
	CursorPage<ConnectionRequestResponse> sent(@AuthenticationPrincipal AuthenticatedUser user,
			CursorPageRequest page) {
		return requests.listSent(user, page).map(ConnectionRequestResponse::of);
	}

	@GetMapping("/me/requests/received")
	@Operation(summary = "Yêu cầu nhận được", description = "Chỉ gồm yêu cầu chưa ghép đôi, mới nhất trước.")
	CursorPage<ConnectionRequestResponse> received(@AuthenticationPrincipal AuthenticatedUser user,
			CursorPageRequest page) {
		return requests.listReceived(user, page).map(ConnectionRequestResponse::of);
	}

	@DeleteMapping("/requests/{requestId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Xóa yêu cầu đã gửi", description = """
			Bên gửi xóa yêu cầu khi chưa ghép đôi (UC60). Mã lỗi: FORBIDDEN (403, là bên nhận), NOT_FOUND (404), \
			REQUEST_MATCHED (409).""")
	void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long requestId) {
		requests.delete(user, requestId);
	}

}

package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import vosor.server.negotiate.application.ChatService;

@RestController
@RequestMapping(ApiPaths.V1)
@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
@Tag(name = "Chat", description = "Chat Standard và chat trong Negotiate, gom theo đối tác (UC23)")
class ChatController {

	private final ChatService chat;

	ChatController(ChatService chat) {
		this.chat = chat;
	}

	@GetMapping("/me/conversations")
	@Operation(summary = "Danh sách chat theo đối tác", description = """
			Mỗi đối tác gồm kênh Standard và các Negotiate, hoạt động gần nhất trước. Đối tác chỉ có kênh Standard chưa \
			có tin nhắn nào thì không hiện. Mã lỗi: INVALID_CURSOR (400).""")
	CursorPage<ChatPartnerResponse> list(@AuthenticationPrincipal AuthenticatedUser user, CursorPageRequest page) {
		return chat.listPartners(user.id(), page).map(ChatPartnerResponse::of);
	}

	@PostMapping("/organizations/{accountId}/conversation")
	@Operation(summary = "Mở chat với một tổ chức", description = """
			Tạo kênh Standard nếu hai bên chưa có, không cần Apply/Interest (BR24); gọi lại thì dùng kênh cũ. Mã lỗi: \
			CANNOT_CHAT_SELF (400), NOT_FOUND (404).""")
	ChatPartnerResponse open(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long accountId) {
		return ChatPartnerResponse.of(chat.open(user.id(), accountId));
	}

	@GetMapping("/conversations/{conversationId}/messages")
	@Operation(summary = "Lịch sử tin nhắn", description = """
			Mới nhất trước; client đảo lại khi hiển thị. Tin mới được đẩy với cùng cấu trúc qua STOMP tới đích \
			/topic/conversations/{conversationId}, có thể trùng hoặc đảo thứ tự: client phân biệt bằng id và xếp theo \
			sentAt. Khi kết nối lại, gọi API này để lấy phần bị lỡ. Mã lỗi: INVALID_CURSOR (400), NOT_FOUND (404, không \
			phải thành viên).""")
	CursorPage<MessageResponse> messages(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long conversationId, CursorPageRequest page) {
		return chat.listMessages(user.id(), conversationId, page).map(MessageResponse::of);
	}

	@PostMapping("/conversations/{conversationId}/messages")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Gửi tin nhắn", description = """
			Dùng cho cả kênh Standard và Negotiate; nội dung tối đa 2.000 ký tự. Mã lỗi: VALIDATION_FAILED (400), \
			NOT_FOUND (404, không phải thành viên), PARTNER_BLOCKED (409), NEGOTIATE_CLOSED (409, Negotiate đã Cancel \
			hoặc Complete).""")
	MessageResponse send(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long conversationId,
			@Valid @RequestBody SendMessageRequest request) {
		return MessageResponse.of(chat.send(user.id(), conversationId, request.content()));
	}

	@PostMapping("/conversations/{conversationId}/read")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Đánh dấu đã đọc hội thoại", description = """
			Gọi khi mở hội thoại và mỗi khi có tin mới trong lúc đang mở. Mã lỗi: NOT_FOUND (404).""")
	void markRead(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long conversationId) {
		chat.markRead(user.id(), conversationId);
	}

}

package vosor.server.common.realtime;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;

@RestController
@RequestMapping(ApiPaths.V1 + "/realtime")
@Tag(name = "Realtime", description = "Kết nối thời gian thực qua STOMP trên WebSocket")
class RealtimeTicketController {

	private final RealtimeTickets tickets;

	RealtimeTicketController(RealtimeTickets tickets) {
		this.tickets = tickets;
	}

	@PostMapping("/tickets")
	@Operation(summary = "Cấp vé kết nối STOMP", description = """
			Dành cho Web: lấy vé qua server Next.js, mở WebSocket tới /ws rồi gửi vé trong header ticket của frame CONNECT. \
			Mobile không cần vé mà gửi header Authorization: Bearer <token> trong CONNECT; Khách không gửi cả hai. Vé dùng \
			một lần, mỗi lần kết nối lại cần vé mới. Client chỉ SUBSCRIBE, không SEND. Lỗi khi CONNECT hoặc SUBSCRIBE trả \
			về frame ERROR, mã lỗi ở header message, rồi kết nối bị đóng. Mã lỗi của API này: UNAUTHORIZED (401), \
			ACCOUNT_BLOCKED (403).""")
	RealtimeTicketResponse issue(@AuthenticationPrincipal AuthenticatedUser user) {
		return new RealtimeTicketResponse(tickets.issue(user.sessionId()), tickets.timeToLive().toSeconds());
	}

}

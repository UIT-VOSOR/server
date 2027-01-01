package vosor.server.common.realtime;

import io.swagger.v3.oas.annotations.media.Schema;

record RealtimeTicketResponse(
		@Schema(description = "Gửi trong header ticket của frame CONNECT, chỉ dùng được một lần") String ticket,
		@Schema(description = "Số giây vé còn hiệu lực", example = "30") long expiresInSeconds) {

	/** Không để vé lọt vào log. */
	@Override
	public String toString() {
		return "RealtimeTicketResponse[expiresInSeconds=%d]".formatted(expiresInSeconds);
	}

}

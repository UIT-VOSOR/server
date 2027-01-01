package vosor.server.common.realtime;

import java.nio.charset.StandardCharsets;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeType;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

import vosor.server.common.BusinessException;

/** Frame ERROR: mã lỗi ở header {@code message}, mô tả ở nội dung. Lỗi ngoài dự kiến không lộ chi tiết. */
@Component
class StompErrorHandler extends StompSubProtocolErrorHandler {

	private static final Logger log = LoggerFactory.getLogger(StompErrorHandler.class);

	private static final MimeType TEXT = new MimeType("text", "plain", StandardCharsets.UTF_8);

	@Override
	protected Message<byte[]> handleInternal(StompHeaderAccessor error, byte[] payload, @Nullable Throwable cause,
			@Nullable StompHeaderAccessor clientFrame) {
		String code = "BAD_REQUEST";
		String detail = "Frame STOMP không hợp lệ.";
		if (cause != null && NestedExceptionUtils.getMostSpecificCause(cause) instanceof BusinessException ex) {
			code = ex.getCode();
			detail = ex.getMessage();
		}
		else if (cause instanceof MessageDeliveryException) {
			// Lỗi trong StompAccessInterceptor. Lỗi khác là Spring từ chối frame sai giao thức, không phải lỗi server
			code = "INTERNAL_ERROR";
			detail = "Đã có lỗi xảy ra. Vui lòng thử lại sau.";
			log.atError().setCause(NestedExceptionUtils.getMostSpecificCause(cause)).log("Lỗi khi xử lý frame STOMP");
		}
		error.setMessage(code);
		error.setContentType(TEXT);
		return super.handleInternal(error, detail.getBytes(StandardCharsets.UTF_8), cause, clientFrame);
	}

}

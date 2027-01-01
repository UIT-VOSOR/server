package vosor.server.common;

import org.jspecify.annotations.Nullable;

/** Cổng thanh toán từ chối yêu cầu hoặc không trả lời. */
public class PaymentGatewayException extends RuntimeException {

	public PaymentGatewayException(String message, @Nullable Throwable cause) {
		super(message, cause);
	}

}

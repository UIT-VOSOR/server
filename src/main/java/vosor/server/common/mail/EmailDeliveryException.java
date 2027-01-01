package vosor.server.common.mail;

import java.util.regex.Pattern;

import org.springframework.core.NestedExceptionUtils;

/**
 * Không chuyển được email. Không giữ exception gốc làm {@code cause}, vì thông báo lỗi của nhà cung cấp có thể chứa địa chỉ
 * người nhận và sẽ bị ghi vào log.
 */
class EmailDeliveryException extends RuntimeException {

	private static final Pattern EMAIL = Pattern.compile("[^\\s<>\"']+@[^\\s<>\"']+");

	EmailDeliveryException(Exception cause) {
		super("Không gửi được email: " + describe(NestedExceptionUtils.getMostSpecificCause(cause)));
	}

	private static String describe(Throwable cause) {
		return cause.getClass().getSimpleName() + ": "
				+ EMAIL.matcher(String.valueOf(cause.getMessage())).replaceAll("***").strip();
	}

}

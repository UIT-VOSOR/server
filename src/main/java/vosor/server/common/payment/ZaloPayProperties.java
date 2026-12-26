package vosor.server.common.payment;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Cấu hình ZaloPay Sandbox ({@code vosor.payment.zalopay.*}).
 *
 * @param key1 khóa ký yêu cầu gửi tới ZaloPay
 * @param key2 khóa kiểm tra callback
 * @param callbackUrl địa chỉ công khai của {@code POST /api/v1/payments/zalopay/callback}; để trống thì kết quả chỉ có
 * qua truy vấn khi đơn hết hạn
 */
@ConfigurationProperties("vosor.payment.zalopay")
record ZaloPayProperties(@Nullable String appId, @Nullable String key1, @Nullable String key2,
		@Nullable String callbackUrl) {

	boolean isComplete() {
		return StringUtils.hasText(appId) && StringUtils.hasText(key1) && StringUtils.hasText(key2);
	}

	/** Không để khóa lọt vào log. */
	@Override
	public String toString() {
		return "ZaloPayProperties[appId=%s, callbackUrl=%s]".formatted(appId, callbackUrl);
	}

}

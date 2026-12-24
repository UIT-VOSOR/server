package vosor.server.common.web;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cách xác định IP người dùng ({@code vosor.client-ip.*}).
 *
 * @param behindCloudflare tin header {@code CF-Connecting-IP}; chỉ bật khi Backend chỉ nhận request qua Cloudflare
 * Tunnel, nếu không client tự đặt được header này
 * @param webProxySecret khóa dùng chung với Web (Workers) để tin IP mà Server Component chuyển tiếp
 */
@ConfigurationProperties("vosor.client-ip")
record ClientIpProperties(boolean behindCloudflare, @Nullable String webProxySecret) {

	/** Không để khóa lọt vào log. */
	@Override
	public String toString() {
		return "ClientIpProperties[behindCloudflare=%s]".formatted(behindCloudflare);
	}

}

package vosor.server.common.web;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

/**
 * Nguồn request được chấp nhận và cách xác định IP người dùng ({@code vosor.client-ip.*}).
 *
 * @param behindCloudflare chỉ nhận request đi qua Cloudflare hoặc từ server Next.js, xem {@link OriginGuardFilter}
 * @param cloudflareSecret khóa mà Cloudflare gắn vào mọi request; bắt buộc khi {@code behindCloudflare}
 * @param webProxySecret khóa dùng chung với server Next.js, để nhận request và tin IP mà Server Component chuyển tiếp
 */
@ConfigurationProperties("vosor.client-ip")
record ClientIpProperties(boolean behindCloudflare, @Nullable String cloudflareSecret,
		@Nullable String webProxySecret) {

	ClientIpProperties {
		Assert.isTrue(!behindCloudflare || StringUtils.hasText(cloudflareSecret),
				"Thiếu khóa do Cloudflare gắn (CLOUDFLARE_ORIGIN_SECRET)");
	}

	/** Không để khóa lọt vào log. */
	@Override
	public String toString() {
		return "ClientIpProperties[behindCloudflare=%s]".formatted(behindCloudflare);
	}

}

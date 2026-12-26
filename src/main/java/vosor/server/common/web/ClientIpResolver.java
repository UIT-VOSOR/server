package vosor.server.common.web;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * IP của người dùng cuối, lần lượt từ:
 * <ol>
 * <li>{@value #FORWARDED_IP_HEADER}, khi {@value #PROXY_SECRET_HEADER} đúng khóa: request do Server Component gửi thay
 * người dùng.</li>
 * <li>{@value #CLOUDFLARE_HEADER}, khi Backend đứng sau Cloudflare Tunnel.</li>
 * <li>Địa chỉ kết nối.</li>
 * </ol>
 */
@Component
public class ClientIpResolver {

	static final String FORWARDED_IP_HEADER = "X-Vosor-Client-Ip";

	static final String PROXY_SECRET_HEADER = "X-Vosor-Proxy-Secret";

	static final String CLOUDFLARE_HEADER = "CF-Connecting-IP";

	/** Chỉ nhận địa chỉ dạng số, để {@link InetAddress#getByName} không bao giờ tra DNS. */
	private static final Pattern NUMERIC_ADDRESS = Pattern
			.compile("\\d{1,3}(\\.\\d{1,3}){3}|(?=.*:)[0-9a-fA-F:.]{2,45}");

	private final ClientIpProperties properties;

	ClientIpResolver(ClientIpProperties properties) {
		this.properties = properties;
	}

	public String resolve(HttpServletRequest request) {
		String ip = null;
		if (isFromWebServer(request)) {
			ip = normalize(request.getHeader(FORWARDED_IP_HEADER));
		}
		if (ip == null && properties.behindCloudflare()) {
			ip = normalize(request.getHeader(CLOUDFLARE_HEADER));
		}
		if (ip == null) {
			ip = normalize(request.getRemoteAddr());
		}
		return ip != null ? ip : "unknown";
	}

	private boolean isFromWebServer(HttpServletRequest request) {
		String secret = properties.webProxySecret();
		String actual = request.getHeader(PROXY_SECRET_HEADER);
		return StringUtils.hasText(secret) && actual != null && MessageDigest.isEqual(
				secret.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * Dạng chuẩn của địa chỉ. IPv6 rút về tiền tố /64, vì một người dùng thường được cấp cả dải này và có thể đổi địa chỉ
	 * tùy ý trong đó.
	 */
	private static @Nullable String normalize(@Nullable String value) {
		if (value == null || !NUMERIC_ADDRESS.matcher(value).matches()) {
			return null;
		}
		try {
			InetAddress address = InetAddress.getByName(value);
			if (address instanceof Inet6Address) {
				byte[] prefix = Arrays.copyOf(Arrays.copyOf(address.getAddress(), 8), 16);
				return InetAddress.getByAddress(prefix).getHostAddress() + "/64";
			}
			return address.getHostAddress();
		}
		catch (UnknownHostException ex) {
			return null;
		}
	}

}

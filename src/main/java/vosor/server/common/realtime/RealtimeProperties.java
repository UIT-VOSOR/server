package vosor.server.common.realtime;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình STOMP ({@code vosor.realtime.*}).
 *
 * @param ticketTtl thời hạn của vé kết nối
 * @param maxSessions số kết nối tối đa của toàn server, gồm cả kết nối chưa gửi CONNECT
 * @param maxSessionsPerAccount vượt thì đóng kết nối cũ nhất của tài khoản
 * @param maxGuestSessions số kết nối tối đa của toàn bộ Khách, nằm trong {@code maxSessions}
 * @param maxGuestSessionsPerIp số kết nối Khách tối đa của một IP; cũng là số kết nối chưa gửi CONNECT tối đa của một IP
 */
@ConfigurationProperties("vosor.realtime")
record RealtimeProperties(@DefaultValue("30s") Duration ticketTtl, @DefaultValue("1000") int maxSessions,
		@DefaultValue("5") int maxSessionsPerAccount, @DefaultValue("300") int maxGuestSessions,
		@DefaultValue("20") int maxGuestSessionsPerIp) {
}

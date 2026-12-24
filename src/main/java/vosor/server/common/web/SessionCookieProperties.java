package vosor.server.common.web;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình cookie phiên ({@code vosor.session-cookie.*}).
 *
 * @param domain tên miền dùng chung cho Web và API; bỏ trống thì cookie chỉ gửi tới đúng host của API
 * @param secure chỉ gửi cookie qua HTTPS; chỉ tắt ở dev
 */
@ConfigurationProperties("vosor.session-cookie")
record SessionCookieProperties(@Nullable String domain, @DefaultValue("true") boolean secure) {
}

package vosor.server.common.web;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình CORS theo môi trường ({@code vosor.cors.*} trong application-&lt;profile&gt;.yaml).
 *
 * @param allowedOrigins origin của Web client/Web admin được gọi API (Mobile app và AI Service không cần CORS)
 * @param maxAge thời gian (giây) trình duyệt được cache kết quả preflight
 */
@ConfigurationProperties("vosor.cors")
public record CorsProperties(@DefaultValue List<String> allowedOrigins, @DefaultValue("3600") long maxAge) {
}

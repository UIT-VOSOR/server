package vosor.server.common.scheduling;

import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình tác vụ định kỳ, nhóm {@code vosor.scheduling}. Khai báo để giá trị được kiểm tra khi khởi động
 * (múi giờ sai thì ứng dụng không chạy) và có trong metadata cấu hình.
 *
 * @param zone múi giờ để hiểu biểu thức cron ({@code @Scheduled(zone = "${vosor.scheduling.zone}")}); JVM chạy theo
 *     UTC nên job theo lịch nghiệp vụ (ví dụ 0 giờ hằng ngày) phải khai báo múi giờ Việt Nam
 */
@ConfigurationProperties("vosor.scheduling")
record SchedulingProperties(@DefaultValue("Asia/Ho_Chi_Minh") ZoneId zone) {
}

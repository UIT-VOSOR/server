package vosor.server.common.scheduling;

import java.time.Duration;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình tác vụ định kỳ, nhóm {@code vosor.scheduling}.
 *
 * @param zone múi giờ để hiểu biểu thức cron ({@code @Scheduled(zone = "${vosor.scheduling.zone}")}); JVM chạy theo
 *     UTC nên job theo lịch nghiệp vụ (ví dụ 0 giờ hằng ngày) phải khai báo múi giờ Việt Nam
 * @param defaultLockAtMostFor thời gian giữ khóa tối đa khi job không tự chỉ định
 * @param lockAtLeastFor thời gian giữ khóa tối thiểu, để instance có đồng hồ lệch một chút không chạy lại cùng lần
 *     chạy; phải nhỏ hơn chu kỳ ngắn nhất của các job
 */
@ConfigurationProperties("vosor.scheduling")
record SchedulingProperties(
		@DefaultValue("Asia/Ho_Chi_Minh") ZoneId zone,
		@DefaultValue("10m") Duration defaultLockAtMostFor,
		@DefaultValue("5s") Duration lockAtLeastFor) {
}

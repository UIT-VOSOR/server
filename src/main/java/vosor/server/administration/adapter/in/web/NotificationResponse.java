package vosor.server.administration.adapter.in.web;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.administration.application.NotificationData;
import vosor.server.administration.application.NotificationRef;
import vosor.server.administration.application.NotificationType;

/** Dùng chung cho REST và {@code /user/queue/notifications}. */
public record NotificationResponse(long id, NotificationType type, String title,
		@Schema(description = "Chi tiết, ví dụ lời cảnh cáo, lý do chặn hoặc từ chối") @Nullable String content,
		@Schema(description = "Loại đối tượng cần mở; đối tượng có thể đã bị xóa") NotificationRef.@Nullable Type refType,
		@Schema(description = "Id đối tượng; với ACCOUNT là id tài khoản tổ chức") @Nullable Long refId, boolean read,
		Instant createdAt) {

	public static NotificationResponse of(NotificationData data) {
		NotificationRef ref = data.ref();
		return new NotificationResponse(data.id(), data.type(), data.title(), data.content(),
				ref != null ? ref.type() : null, ref != null ? ref.id() : null, data.read(), data.createdAt());
	}

}

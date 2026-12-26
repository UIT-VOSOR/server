package vosor.server.administration.application;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/** Thông báo đã lưu; {@code ref} là {@code null} khi không gắn với đối tượng nào. */
public record NotificationData(long id, NotificationType type, String title, @Nullable String content,
		@Nullable NotificationRef ref, boolean read, Instant createdAt) {
}

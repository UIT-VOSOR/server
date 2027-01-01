package vosor.server.administration;

/** Một thông báo mới vừa được lưu (UC36); dùng để đẩy tới client đang kết nối. */
public record NotificationCreatedEvent(long notificationId, long accountId) {
}

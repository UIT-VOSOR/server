package vosor.server.account;

/** Quản trị viên vừa gỡ cảnh cáo (UC37); dùng để tạo thông báo {@code WARNING}. Không phát khi cảnh cáo tự hết hạn. */
public record WarningRemovedEvent(long warningId, long accountId) {
}

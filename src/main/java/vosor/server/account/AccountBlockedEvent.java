package vosor.server.account;

/**
 * Tổ chức vừa bị chặn (UC37, UC44); dùng để tạo thông báo {@code BLOCK} và đóng kết nối STOMP.
 *
 * @param reason lý do chặn
 */
public record AccountBlockedEvent(long blockId, long accountId, String reason) {
}

package vosor.server.account;

/** Tổ chức vừa bị chặn (UC37, UC44); dùng để tạo thông báo {@code BLOCK} và đóng phiên WAMP (Phase 2). */
public record AccountBlockedEvent(long blockId, long accountId) {
}

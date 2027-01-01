package vosor.server.account;

/** Tổ chức vừa được bỏ chặn (UC37); dùng để tạo thông báo {@code BLOCK}. */
public record AccountUnblockedEvent(long blockId, long accountId) {
}

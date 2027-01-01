package vosor.server.account;

import java.util.List;

/**
 * Các phiên đăng nhập vừa bị đóng do đăng xuất hoặc đặt lại mật khẩu; dùng để đóng kết nối STOMP mở bằng các phiên này.
 *
 * @param sessionIds id trong {@code login_sessions}, các bản ghi đã bị xóa
 */
public record LoginSessionsClosedEvent(List<Long> sessionIds) {
}

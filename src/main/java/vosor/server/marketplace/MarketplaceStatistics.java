package vosor.server.marketplace;

import java.time.Instant;

/** Số liệu Marketplace cho trang Thống kê (UC40). */
public interface MarketplaceStatistics {

	/**
	 * Bài đăng chưa xóa và yêu cầu Apply/Interest được tạo trong khoảng {@code [from, to)}. Yêu cầu đã xóa hoặc đã được
	 * thay bằng lần gửi lại không còn được đếm.
	 */
	MarketplaceFigures summarize(Instant from, Instant to);

	record MarketplaceFigures(long posts, long applyRequests, long interestRequests) {
	}

}

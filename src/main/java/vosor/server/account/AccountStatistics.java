package vosor.server.account;

import java.time.Instant;

/** Số liệu tài khoản cho trang Thống kê (UC40). Chỉ tính tổ chức đã xác thực email. */
public interface AccountStatistics {

	/** Số tổ chức mới tính trong khoảng {@code [from, to)}, các số còn lại là hiện tại. */
	AccountFigures summarize(Instant from, Instant to);

	record AccountFigures(long volunteers, long sponsors, long newVolunteers, long newSponsors, long warned,
			long blocked, long pendingVerificationRequests) {
	}

}

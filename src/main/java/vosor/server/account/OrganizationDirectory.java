package vosor.server.account;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Tra cứu tổ chức cho các module khác. Id không tồn tại thì không có trong kết quả. */
public interface OrganizationDirectory {

	/** @return tổ chức theo id tài khoản */
	Map<Long, Organization> findByAccountIds(Collection<Long> accountIds);

	/** @return tổ chức theo id trong {@code volunteer_portfolios} */
	Map<Long, Organization> findByVolunteerPortfolioIds(Collection<Long> portfolioIds);

	/** @return tổ chức theo id trong {@code sponsor_portfolios} */
	Map<Long, Organization> findBySponsorPortfolioIds(Collection<Long> portfolioIds);

	/** Tổ chức có portfolio công khai; rỗng nếu không tồn tại hoặc chưa xác thực email (UC06). */
	Optional<Organization> findPublic(long accountId);

	/** Email đăng nhập, chỉ dùng để gửi email hệ thống; không trả cho client hay ghi vào log. */
	Optional<String> findLoginEmail(long accountId);

	/** Id các tài khoản đang bị chặn, để loại nội dung của họ ngay trong truy vấn, trước khi phân trang. */
	Set<Long> findBlockedAccountIds();

}

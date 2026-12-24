package vosor.server.account.application.port;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

/** Đọc thông tin rút gọn của nhiều tổ chức trong một truy vấn. */
public interface OrganizationRepository {

	List<OrganizationData> findByAccountIds(Collection<Long> accountIds);

	List<OrganizationData> findByVolunteerPortfolioIds(Collection<Long> portfolioIds);

	List<OrganizationData> findBySponsorPortfolioIds(Collection<Long> portfolioIds);

	Set<Long> findBlockedAccountIds();

	record OrganizationData(long accountId, long portfolioId, UserRole role, String name, @Nullable String logoKey,
			boolean verified, AccountStatus status) {
	}

}

package vosor.server.account;

import java.net.URI;

import org.jspecify.annotations.Nullable;

import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

/**
 * Thông tin tổ chức mà module khác được dùng.
 *
 * @param portfolioId id trong {@code volunteer_portfolios} hoặc {@code sponsor_portfolios}, tùy {@code role}
 * @param role {@link UserRole#VOLUNTEER} hoặc {@link UserRole#SPONSOR}
 * @param logoUrl URL có chữ ký, hạn 5 phút
 */
public record Organization(long accountId, long portfolioId, UserRole role, String name, @Nullable URI logoUrl,
		boolean verified, AccountStatus status) {

	public boolean isBlocked() {
		return status == AccountStatus.BLOCKED;
	}

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "Organization[accountId=%d, role=%s]".formatted(accountId, role);
	}

}

package vosor.server.account.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.account.application.OrganizationContact;
import vosor.server.account.application.SponsorDetails;
import vosor.server.account.application.VolunteerDetails;
import vosor.server.account.domain.WarningPeriod;
import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

/** Portfolio của tổ chức ({@code volunteer_portfolios}, {@code sponsor_portfolios}, {@code account_fields}). */
public interface PortfolioRepository {

	/** Portfolio của tài khoản đã xác thực email; rỗng nếu chưa xác thực hoặc không tồn tại. */
	Optional<PortfolioData> find(long accountId);

	/** Mọi cảnh cáo của tổ chức, mới nhất trước (BR35). */
	List<WarningPeriod> findWarnings(long accountId);

	void updateVolunteer(long accountId, String name, OrganizationContact contact, VolunteerDetails details,
			Set<Long> fieldIds, Instant now);

	/**
	 * @throws org.springframework.dao.DataIntegrityViolationException nếu mã số thuế thuộc Sponsor khác
	 */
	void updateSponsor(long accountId, String name, OrganizationContact contact, SponsorDetails details,
			Set<Long> fieldIds, Instant now);

	/**
	 * Đổi logo, hoặc gỡ logo nếu {@code logoKey} là {@code null}.
	 *
	 * @return khóa của logo cũ
	 */
	@Nullable String replaceLogo(long accountId, @Nullable String logoKey, Instant now);

	/**
	 * @param volunteer chỉ có với Volunteer
	 * @param sponsor chỉ có với Sponsor
	 */
	record PortfolioData(long accountId, UserRole organizationType, AccountStatus status, boolean verified,
			String name, @Nullable String logoKey, OrganizationContact contact, List<FieldItem> fields,
			@Nullable VolunteerDetails volunteer, @Nullable SponsorDetails sponsor) {
	}

	record FieldItem(long id, String name, @Nullable String description) {
	}

}

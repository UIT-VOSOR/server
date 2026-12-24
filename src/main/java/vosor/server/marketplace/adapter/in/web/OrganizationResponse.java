package vosor.server.marketplace.adapter.in.web;

import java.net.URI;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

record OrganizationResponse(
		long accountId,
		@Schema(description = "VOLUNTEER hoặc SPONSOR") UserRole organizationType,
		String name,
		@Schema(description = "URL tạm thời của logo, hạn 5 phút; không lưu lại") @Nullable URI logoUrl,
		@Schema(description = "Có tick xanh Verified") boolean verified,
		@Schema(description = "Trạng thái tài khoản (BR33)") AccountStatus status) {

	static OrganizationResponse of(Organization organization) {
		return new OrganizationResponse(organization.accountId(), organization.role(), organization.name(),
				organization.logoUrl(), organization.verified(), organization.status());
	}

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "OrganizationResponse[accountId=%d]".formatted(accountId);
	}

}

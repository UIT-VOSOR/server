package vosor.server.account.adapter.in.web;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import vosor.server.account.application.ManagedOrganization;
import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

record ManagedOrganizationResponse(
		long accountId,
		@Schema(description = "VOLUNTEER hoặc SPONSOR") UserRole organizationType,
		String name,
		@Schema(description = "Email đăng nhập") String email,
		@Schema(description = "Trạng thái tài khoản (BR33)") AccountStatus status,
		@Schema(description = "Có tick xanh Verified") boolean verified,
		Instant createdAt) {

	static ManagedOrganizationResponse of(ManagedOrganization organization) {
		return new ManagedOrganizationResponse(organization.accountId(), organization.type(), organization.name(),
				organization.email(), organization.status(), organization.verified(), organization.createdAt());
	}

}

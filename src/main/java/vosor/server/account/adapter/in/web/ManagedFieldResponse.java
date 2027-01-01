package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.application.FieldManagementService.ManagedField;

record ManagedFieldResponse(long id, String name, @Nullable String description,
		@Schema(description = "Số tổ chức đang dùng") long organizationCount,
		@Schema(description = "Số Proposal đang dùng") long proposalCount,
		@Schema(description = "Số Package đang dùng") long packageCount) {

	static ManagedFieldResponse of(ManagedField managed) {
		return new ManagedFieldResponse(managed.field().id(), managed.field().name(), managed.field().description(),
				managed.organizations(), managed.proposals(), managed.packages());
	}

}

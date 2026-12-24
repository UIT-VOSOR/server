package vosor.server.marketplace.adapter.in.web;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

import vosor.server.common.Visibility;
import vosor.server.marketplace.application.PostContent;

record PostRequest(
		@NotBlank(message = ValidationMessages.REQUIRED) String caption,
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "PUBLIC: mọi người; VERIFIED_ONLY: tổ chức có tick xanh; ONLY_ME: chỉ chủ bài")
		Visibility visibility,
		@Schema(description = "Volunteer: đúng một Proposal; Sponsor: để trống") @Nullable Long proposalId,
		@Schema(description = "Sponsor: ít nhất một Package; Volunteer: để trống")
		@Nullable Set<@NotNull Long> packageIds) {

	PostContent toContent() {
		return new PostContent(caption, visibility, proposalId, packageIds != null ? packageIds : Set.of());
	}

}

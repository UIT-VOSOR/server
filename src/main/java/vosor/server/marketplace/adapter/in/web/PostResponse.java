package vosor.server.marketplace.adapter.in.web;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.common.Visibility;
import vosor.server.marketplace.application.PostDetails;
import vosor.server.portfolio.ProposalInfo;

record PostResponse(
		long id,
		@Schema(description = "Tổ chức đăng bài") OrganizationResponse author,
		@Schema(description = "Nội dung do tổ chức nhập, có thể chứa HTML; client phải lọc trước khi hiển thị")
		String caption,
		Visibility visibility,
		@Schema(description = "Chỉ có ở bài của Volunteer") @Nullable ProposalResponse proposal,
		@Schema(description = "Chỉ có ở bài của Sponsor") List<PackageResponse> packages,
		Instant createdAt,
		Instant updatedAt) {

	static PostResponse of(PostDetails post) {
		ProposalInfo proposal = post.proposal();
		return new PostResponse(post.id(), OrganizationResponse.of(post.author()), post.caption(), post.visibility(),
				proposal != null ? ProposalResponse.of(proposal) : null,
				post.packages().stream().map(PackageResponse::of).toList(), post.createdAt(), post.updatedAt());
	}

}

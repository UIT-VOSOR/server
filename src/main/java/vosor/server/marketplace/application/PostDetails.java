package vosor.server.marketplace.application;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.common.Visibility;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;

/** Bài đăng để hiển thị, kèm tổ chức đăng và phần đính kèm theo thông tin hiện hành (UC07-BR2). */
public record PostDetails(long id, Organization author, String caption, Visibility visibility,
		@Nullable ProposalInfo proposal, List<PackageInfo> packages, Instant createdAt, Instant updatedAt) {
}

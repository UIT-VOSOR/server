package vosor.server.marketplace.domain;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.common.Visibility;

/**
 * Bài đăng chưa bị xóa.
 *
 * @param proposalId Proposal đính kèm, chỉ có ở bài của Volunteer
 * @param packageIds các Package đính kèm, chỉ có ở bài của Sponsor
 */
public record Post(long id, long authorAccountId, String caption, Visibility visibility, @Nullable Long proposalId,
		List<Long> packageIds, Instant createdAt, Instant updatedAt) {
}

package vosor.server.marketplace.application;

import org.jspecify.annotations.Nullable;

import vosor.server.common.Visibility;

/** Tiêu chí lọc bài đăng khi rà soát; tiêu chí để trống thì không áp dụng. */
public record ManagedPostCriteria(@Nullable String keyword, @Nullable Long authorAccountId,
		@Nullable Visibility visibility) {
}

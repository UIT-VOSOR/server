package vosor.server.marketplace.application;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.common.Visibility;

/** Nội dung bài đăng do chủ bài nhập. */
public record PostContent(String caption, Visibility visibility, @Nullable Long proposalId, Set<Long> packageIds) {

	public PostContent {
		caption = caption.strip();
		packageIds = Set.copyOf(packageIds);
	}

}

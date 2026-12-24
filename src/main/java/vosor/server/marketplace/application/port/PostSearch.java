package vosor.server.marketplace.application.port;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.Viewer;
import vosor.server.marketplace.application.PostCriteria;
import vosor.server.marketplace.domain.Post;
import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.ScaleLevel;

/** Tìm kiếm và lọc bài đăng (UC08, AD-12). */
public interface PostSearch {

	/**
	 * Bài đăng người xem được phép xem, mới nhất trước.
	 *
	 * @param hiddenAuthorIds tài khoản bị ẩn bài
	 */
	CursorPage<Post> search(Viewer viewer, PostCriteria criteria, Set<Long> hiddenAuthorIds, CursorPageRequest page);

	/** Ghi hoặc thay dữ liệu tìm kiếm của một bài. */
	void index(long postId, Document document);

	/**
	 * @param text caption, tên và mô tả của phần đính kèm, nguyên văn
	 * @param cashAmounts số tiền của các Package hiện kim
	 */
	record Document(String text, Set<Long> fieldIds, @Nullable Integer participantCount,
			@Nullable ScaleLevel scaleLevel, @Nullable BigDecimal requiredBudget, Set<PackageType> packageTypes,
			List<BigDecimal> cashAmounts) {
	}

}

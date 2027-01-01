package vosor.server.marketplace.application;

import java.math.BigDecimal;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.ScaleLevel;

/**
 * Tiêu chí tìm kiếm và lọc (UC08); tiêu chí để trống thì không áp dụng, các tiêu chí kết hợp bằng "và".
 *
 * @param fieldIds có ít nhất một trong các lĩnh vực
 * @param scaleLevels thuộc một trong các cấp quy mô
 */
public record PostCriteria(@Nullable String keyword, Set<Long> fieldIds, Set<ScaleLevel> scaleLevels,
		@Nullable Integer minParticipants, @Nullable Integer maxParticipants, @Nullable BigDecimal minBudget,
		@Nullable BigDecimal maxBudget, @Nullable BigDecimal minCashAmount, @Nullable BigDecimal maxCashAmount,
		@Nullable PackageType packageType) {

	public PostCriteria {
		keyword = keyword == null || keyword.isBlank() ? null : keyword.strip();
	}

}

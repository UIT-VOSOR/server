package vosor.server.portfolio;

import java.math.BigDecimal;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Package theo thông tin hiện hành.
 *
 * @param cashAmount VNĐ, luôn có khi {@code type} là {@link PackageType#CASH}
 * @param items chỉ có khi {@code type} là {@link PackageType#IN_KIND}
 */
public record PackageInfo(long id, long sponsorPortfolioId, String name, @Nullable String description,
		PackageType type, @Nullable BigDecimal cashAmount, @Nullable String expectedBenefits, OpenStatus status,
		List<Long> fieldIds, List<Item> items) {

	public boolean isOpen() {
		return status == OpenStatus.OPEN;
	}

	/** Một hiện vật; {@code id} giữ nguyên khi sửa Package, {@code estimatedValue} là giá trị ước tính, VNĐ. */
	public record Item(long id, String name, int quantity, @Nullable String unit, @Nullable BigDecimal estimatedValue) {
	}

}

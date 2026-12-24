package vosor.server.portfolio.application;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

import vosor.server.common.BusinessException;
import vosor.server.common.TextInput;
import vosor.server.portfolio.PackageType;

/** Nội dung Package do Sponsor nhập (UC15-BR2). */
public record PackageContent(String name, @Nullable String description, Set<Long> fieldIds, PackageType type,
		@Nullable BigDecimal cashAmount, List<Item> items, @Nullable String expectedBenefits,
		List<CustomField> customFields) {

	public PackageContent {
		name = name.strip();
		description = TextInput.blankToNull(description);
		fieldIds = Set.copyOf(fieldIds);
		items = List.copyOf(items);
		expectedBenefits = TextInput.blankToNull(expectedBenefits);
		customFields = CustomField.normalize(customFields);
		boolean cash = type == PackageType.CASH;
		if (cash ? cashAmount == null : items.isEmpty()) {
			// MSG 27
			throw new BusinessException(HttpStatus.BAD_REQUEST, "PACKAGE_VALUE_REQUIRED",
					"Vui lòng nhập số tiền (hiện kim) hoặc ít nhất một hiện vật (hiện vật).");
		}
		if (cash ? !items.isEmpty() : cashAmount != null) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "PACKAGE_VALUE_MISMATCH",
					"Package hiện kim chỉ có số tiền, Package hiện vật chỉ có danh sách hiện vật.");
		}
	}

	/** Hiện vật có id phải là hiện vật đang có của Package, mỗi id xuất hiện một lần. */
	void requireItemsIn(Set<Long> currentItemIds) {
		List<Long> ids = keptItemIds();
		if (!currentItemIds.containsAll(ids) || new HashSet<>(ids).size() != ids.size()) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "PACKAGE_ITEM_NOT_FOUND",
					"Hiện vật không thuộc Package này hoặc bị lặp lại.");
		}
	}

	/** Id các hiện vật cũ được giữ lại. */
	public List<Long> keptItemIds() {
		return items.stream().map(Item::id).filter(Objects::nonNull).toList();
	}

	/** @param id hiện vật đang có cần sửa; {@code null} là thêm mới */
	public record Item(@Nullable Long id, String name, int quantity, @Nullable String unit,
			@Nullable BigDecimal estimatedValue) {

		public Item {
			name = name.strip();
			unit = TextInput.blankToNull(unit);
		}

	}

}

package vosor.server.portfolio.adapter.in.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.application.PackageContent;

/** Toàn bộ nội dung Package; khi sửa, trường tùy chọn để trống là xóa giá trị cũ. */
record PackageRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG) String name,
		@Nullable String description,
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Schema(description = "Id các lĩnh vực chọn từ danh mục, ít nhất một") Set<@NotNull Long> fieldIds,
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "CASH: hiện kim; IN_KIND: hiện vật") PackageType type,
		@Positive(message = ValidationMessages.NOT_POSITIVE)
		@Digits(integer = ValidationMessages.MONEY_DIGITS, fraction = 0, message = ValidationMessages.NOT_WHOLE_VND)
		@DecimalMax(value = "200000000", message = "Số tiền hiện kim không được vượt quá 200.000.000 VNĐ.")
		@Schema(description = "Số tiền, VNĐ; bắt buộc với CASH, để trống với IN_KIND")
		@Nullable BigDecimal cashAmount,
		@Size(max = ValidationMessages.MAX_ROWS, message = ValidationMessages.TOO_MANY)
		@Schema(description = "Hiện vật theo thứ tự hiển thị; ít nhất một với IN_KIND, để trống với CASH")
		@Nullable List<@NotNull @Valid PackageItemRequest> items,
		@Schema(description = "Quyền lợi mong muốn nhận") @Nullable String expectedBenefits,
		@Size(max = ValidationMessages.MAX_ROWS, message = ValidationMessages.TOO_MANY)
		@Schema(description = "Trường tùy biến theo thứ tự hiển thị; khi sửa thì thay toàn bộ")
		@Nullable List<@NotNull @Valid CustomFieldRequest> customFields) {

	record PackageItemRequest(
			@Schema(description = """
					Khi sửa Package: id của hiện vật giữ lại, để trống là thêm mới; hiện vật không có trong danh sách \
					bị xóa. Khi tạo: để trống""") @Nullable Long id,
			@NotBlank(message = ValidationMessages.REQUIRED)
			@Size(max = 255, message = ValidationMessages.TOO_LONG) String name,
			@NotNull(message = ValidationMessages.REQUIRED)
			@Positive(message = ValidationMessages.NOT_POSITIVE) Integer quantity,
			@Size(max = 50, message = ValidationMessages.TOO_LONG) @Nullable String unit,
			@Positive(message = ValidationMessages.NOT_POSITIVE)
			@Digits(integer = ValidationMessages.MONEY_DIGITS, fraction = 0,
					message = ValidationMessages.NOT_WHOLE_VND)
			@Schema(description = "Giá trị ước tính, VNĐ") @Nullable BigDecimal estimatedValue) {
	}

	PackageContent toContent() {
		List<PackageContent.Item> contentItems = items == null ? List.of()
				: items.stream().map(item -> new PackageContent.Item(item.id(), item.name(), item.quantity(),
						item.unit(), item.estimatedValue())).toList();
		return new PackageContent(name, description, fieldIds, type, cashAmount, contentItems, expectedBenefits,
				CustomFieldRequest.toCustomFields(customFields));
	}

}

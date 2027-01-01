package vosor.server.negotiate.adapter.in.web;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.application.ChecklistContent;
import vosor.server.negotiate.application.ChecklistItem;

record ChecklistItemRequest(
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "CASH: khoản hiện kim; IN_KIND: hiện vật. Không đổi được khi sửa")
		ChecklistItem.Type type,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 500, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Mô tả khoản hiện kim hoặc tên hiện vật") String description,
		@Positive(message = ValidationMessages.NOT_POSITIVE)
		@Digits(integer = 15, fraction = 0, message = "Số tiền phải là số nguyên.")
		@DecimalMax(value = "200000000", message = "Số tiền hiện kim không được vượt quá 200.000.000 VNĐ.")
		@Schema(description = "VNĐ; bắt buộc với CASH, để trống với IN_KIND") @Nullable BigDecimal amount,
		@Positive(message = ValidationMessages.NOT_POSITIVE)
		@Schema(description = "Bắt buộc với IN_KIND, để trống với CASH") @Nullable Integer quantity,
		@Size(max = 50, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Đơn vị của hiện vật") @Nullable String unit) {

	ChecklistContent toContent() {
		return new ChecklistContent(type, description, amount, quantity, unit);
	}

}

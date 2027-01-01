package vosor.server.marketplace.adapter.in.web;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageType;

@Schema(description = "Package theo thông tin hiện hành")
record PackageResponse(
		long id,
		String name,
		@Nullable String description,
		@Schema(description = "CASH: hiện kim; IN_KIND: hiện vật") PackageType type,
		@Schema(description = "Số tiền của Package hiện kim, VNĐ") @Nullable BigDecimal cashAmount,
		@Nullable String expectedBenefits,
		@Schema(description = "CLOSED thì bài đăng không nhận Apply/Interest") OpenStatus status,
		@Schema(description = "Id lĩnh vực, tra tên ở GET /fields") List<Long> fieldIds,
		@Schema(description = "Danh sách của Package hiện vật") List<PackageItemResponse> items) {

	record PackageItemResponse(String name, int quantity, @Nullable String unit,
			@Schema(description = "Giá trị ước tính, VNĐ") @Nullable BigDecimal estimatedValue) {
	}

	static PackageResponse of(PackageInfo item) {
		return new PackageResponse(item.id(), item.name(), item.description(), item.type(), item.cashAmount(),
				item.expectedBenefits(), item.status(), item.fieldIds(),
				item.items().stream().map(good -> new PackageItemResponse(good.name(), good.quantity(), good.unit(),
						good.estimatedValue())).toList());
	}

}

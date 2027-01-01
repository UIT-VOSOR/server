package vosor.server.portfolio.adapter.in.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.application.PackageDetails;

@Schema(description = "Nội dung do tổ chức nhập, có thể chứa HTML; client phải lọc trước khi hiển thị")
record PackageDetailsResponse(
		long id,
		@Schema(description = "Tài khoản sở hữu, dùng với GET /organizations/{accountId}") long ownerAccountId,
		String name,
		@Nullable String description,
		@Schema(description = "Id lĩnh vực, tra tên ở GET /fields") List<Long> fieldIds,
		@Schema(description = "CASH: hiện kim; IN_KIND: hiện vật") PackageType type,
		@Schema(description = "Số tiền của Package hiện kim, VNĐ") @Nullable BigDecimal cashAmount,
		@Schema(description = "Danh sách của Package hiện vật") List<PackageItemDetailsResponse> items,
		@Nullable String expectedBenefits,
		List<CustomFieldResponse> customFields,
		@Schema(description = "Chỉ mục OPEN được đính kèm (BR21)") OpenStatus status,
		Instant createdAt,
		Instant updatedAt) {

	record PackageItemDetailsResponse(@Schema(description = "Gửi lại khi sửa Package để giữ hiện vật") long id,
			String name, int quantity, @Nullable String unit,
			@Schema(description = "Giá trị ước tính, VNĐ") @Nullable BigDecimal estimatedValue) {
	}

	static PackageDetailsResponse of(PackageDetails details) {
		PackageInfo info = details.data().info();
		return new PackageDetailsResponse(info.id(), details.ownerAccountId(), info.name(), info.description(),
				info.fieldIds(), info.type(), info.cashAmount(),
				info.items().stream().map(item -> new PackageItemDetailsResponse(item.id(), item.name(),
						item.quantity(), item.unit(), item.estimatedValue())).toList(),
				info.expectedBenefits(), details.data().customFields().stream().map(CustomFieldResponse::of).toList(),
				info.status(), details.data().createdAt(), details.data().updatedAt());
	}

}

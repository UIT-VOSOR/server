package vosor.server.negotiate.adapter.in.web;

import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

record SelectPackagesRequest(
		@NotNull(message = ValidationMessages.REQUIRED)
		@Schema(description = "Toàn bộ Package áp dụng; để rỗng là bỏ chọn hết") Set<@NotNull Long> packageIds) {
}

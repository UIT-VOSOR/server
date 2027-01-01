package vosor.server.portfolio.adapter.in.web;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import vosor.server.portfolio.application.CustomField;

@Schema(description = "Trường tùy biến; dòng trống cả tên lẫn nội dung thì được bỏ qua")
record CustomFieldRequest(
		@Size(max = 255, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Tên trường, bắt buộc nếu có nội dung") @Nullable String label,
		@Nullable String value) {

	static List<CustomField> toCustomFields(@Nullable List<CustomFieldRequest> fields) {
		return fields == null ? List.of()
				: fields.stream().map(field -> new CustomField(field.label(), field.value())).toList();
	}

}

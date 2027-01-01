package vosor.server.negotiate.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Tên file tối đa 250 ký tự, để còn chỗ thêm đuôi trong cột 255 ký tự. */
record ReplaceContractRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Schema(description = "uploadKey nhận được khi xin URL tải lên") String uploadKey,
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 250, message = ValidationMessages.TOO_LONG)
		@Schema(description = "Tên file hiển thị và khi tải về; thiếu đuôi đúng định dạng thì được thêm vào",
				example = "Hợp đồng tài trợ.pdf") String fileName) {
}

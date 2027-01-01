package vosor.server.postreport.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

record PublishFormRequest(
		@NotNull(message = PublishFormRequest.CONFIRMATION)
		@AssertTrue(message = PublishFormRequest.CONFIRMATION)
		@Schema(description = "Gửi true sau khi người dùng đồng ý ở hộp thoại: \"" + PublishFormRequest.CONFIRMATION
				+ "\"") Boolean confirmed) {

	static final String CONFIRMATION = "Sau khi công bố, bạn không thể sửa form đánh giá này nữa. "
			+ "Bạn có chắc chắn muốn công bố?";

}

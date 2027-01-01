package vosor.server.postreport.adapter.in.web;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import vosor.server.postreport.application.EvidenceService;
import vosor.server.postreport.application.NewEvidence;

record SubmitEvidencesRequest(
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Size(max = EvidenceService.MAX_IMAGES, message = "Chỉ nộp được tối đa {max} ảnh.")
		List<@NotNull(message = ValidationMessages.REQUIRED) @Valid ImageRequest> images) {

	record ImageRequest(
			@NotBlank(message = ValidationMessages.REQUIRED)
			@Schema(description = "uploadKey nhận được khi xin URL tải lên") String uploadKey,
			@Size(max = 500, message = ValidationMessages.TOO_LONG)
			@Schema(description = "Chú thích, không bắt buộc") @Nullable String caption) {
	}

	List<NewEvidence> toEvidences() {
		return images.stream().map(image -> new NewEvidence(image.uploadKey(), image.caption())).toList();
	}

}

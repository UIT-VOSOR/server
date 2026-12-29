package vosor.server.postreport.adapter.in.web;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import vosor.server.postreport.application.FormContent;
import vosor.server.postreport.application.QuestionType;

record ReviewFormRequest(
		@NotBlank(message = ValidationMessages.REQUIRED)
		@Size(max = 255, message = ValidationMessages.TOO_LONG) String title,
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Size(max = 20, message = "Form có tối đa {max} câu hỏi.")
		@Schema(description = "Theo thứ tự hiển thị, tối đa 20 câu")
		List<@NotNull(message = ValidationMessages.REQUIRED) @Valid QuestionRequest> questions) {

	record QuestionRequest(
			@NotNull(message = ValidationMessages.REQUIRED)
			@Schema(description = "STAR: chấm 1–5 sao; TEXT: trả lời bằng văn bản") QuestionType type,
			@NotBlank(message = ValidationMessages.REQUIRED)
			@Size(max = 500, message = ValidationMessages.TOO_LONG) String content) {
	}

	FormContent toContent() {
		return new FormContent(title, questions.stream()
				.map(question -> new FormContent.Question(question.type(), question.content())).toList());
	}

}

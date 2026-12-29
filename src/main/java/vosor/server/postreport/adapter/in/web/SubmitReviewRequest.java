package vosor.server.postreport.adapter.in.web;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import vosor.server.postreport.application.Review;

record SubmitReviewRequest(
		@NotEmpty(message = ValidationMessages.REQUIRED)
		@Schema(description = "Mỗi câu hỏi của partnerForm một câu trả lời")
		List<@NotNull(message = ValidationMessages.REQUIRED) @Valid AnswerRequest> answers) {

	record AnswerRequest(
			@NotNull(message = ValidationMessages.REQUIRED) Long questionId,
			@Min(value = 1, message = "Số sao phải từ 1 đến 5.") @Max(value = 5, message = "Số sao phải từ 1 đến 5.")
			@Schema(description = "Bắt buộc với câu STAR, để trống với câu TEXT") @Nullable Integer star,
			@Size(max = 2000, message = ValidationMessages.TOO_LONG)
			@Schema(description = "Bắt buộc với câu TEXT, để trống với câu STAR") @Nullable String text) {
	}

	List<Review.Answer> toAnswers() {
		return answers.stream()
				.map(answer -> new Review.Answer(answer.questionId(), answer.star(), answer.text())).toList();
	}

}

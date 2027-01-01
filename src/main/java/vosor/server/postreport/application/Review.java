package vosor.server.postreport.application;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Đánh giá của một bên về đối tác, theo form của đối tác.
 *
 * @param answers chỉ gồm câu trả lời chưa bị xóa
 */
public record Review(long id, long postReportId, long formId, long reviewerAccountId, Instant submittedAt,
		List<Answer> answers) {

	/** {@code star} cho câu {@link QuestionType#STAR}, {@code text} cho câu {@link QuestionType#TEXT}. */
	public record Answer(long questionId, @Nullable Integer star, @Nullable String text) {
	}

}

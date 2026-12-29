package vosor.server.postreport.application;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Form đánh giá do một bên soạn về chính mình; đối tác là bên điền (BR25).
 *
 * @param publishedAt {@code null} là bản nháp: chỉ bên soạn thấy và sửa được; công bố rồi thì ngược lại (D-26)
 * @param questions theo thứ tự hiển thị
 */
public record ReviewForm(long id, long postReportId, long creatorAccountId, String title,
		@Nullable Instant publishedAt, List<Question> questions) {

	public record Question(long id, QuestionType type, String content) {
	}

	public boolean isPublished() {
		return publishedAt != null;
	}

}

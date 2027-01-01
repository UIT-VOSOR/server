package vosor.server.postreport.application;

import java.util.List;

/** Nội dung form do người dùng soạn; bỏ khoảng trắng ở hai đầu. */
public record FormContent(String title, List<Question> questions) {

	public FormContent {
		title = title.strip();
		questions = List.copyOf(questions);
	}

	public record Question(QuestionType type, String content) {

		public Question {
			content = content.strip();
		}

	}

}

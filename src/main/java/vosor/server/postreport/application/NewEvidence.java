package vosor.server.postreport.application;

import org.jspecify.annotations.Nullable;

import vosor.server.common.TextInput;

/**
 * Ảnh minh chứng đang được nộp.
 *
 * @param key khóa tạm khi nhận từ client, khóa chính thức khi lưu vào CSDL
 */
public record NewEvidence(String key, @Nullable String caption) {

	public NewEvidence {
		caption = TextInput.blankToNull(caption);
	}

}

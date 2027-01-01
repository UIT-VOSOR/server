package vosor.server.portfolio.application;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

import vosor.server.common.BusinessException;
import vosor.server.common.TextInput;

/** Trường tùy biến do tổ chức tự thêm; thứ tự theo danh sách. */
public record CustomField(@Nullable String label, @Nullable String value) {

	public CustomField {
		label = TextInput.blankToNull(label);
		value = TextInput.blankToNull(value);
	}

	/** Bỏ các dòng trống; dòng có nội dung thì phải có tên trường (UC10-BR2). */
	static List<CustomField> normalize(List<CustomField> fields) {
		List<CustomField> filled = fields.stream().filter(field -> field.label() != null || field.value() != null)
				.toList();
		if (filled.stream().anyMatch(field -> field.label() == null)) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "CUSTOM_FIELD_LABEL_REQUIRED",
					"Vui lòng nhập tên cho trường tùy biến.");
		}
		return filled;
	}

}

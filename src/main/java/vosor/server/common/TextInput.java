package vosor.server.common;

import org.jspecify.annotations.Nullable;

/** Ô nhập tùy chọn để trống được lưu là {@code null}, ví dụ để nhiều Sponsor cùng bỏ trống mã số thuế. */
public final class TextInput {

	private TextInput() {
	}

	public static @Nullable String blankToNull(@Nullable String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}

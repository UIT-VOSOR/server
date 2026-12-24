package vosor.server.account.domain;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Quy tắc mật khẩu của tổ chức (UC01-BR1, UC03-BR4). */
public final class PasswordPolicy {

	/** bcrypt chỉ băm được tối đa 72 byte; dài hơn thì từ chối thay vì âm thầm cắt bớt. */
	public static final int MAX_BYTES = 72;

	private static final Pattern STRONG = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,}$");

	private PasswordPolicy() {
	}

	/** Ít nhất 8 ký tự, gồm cả chữ và số. */
	public static boolean isStrong(String password) {
		return STRONG.matcher(password).matches();
	}

	public static boolean isTooLong(String password) {
		return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
	}

}

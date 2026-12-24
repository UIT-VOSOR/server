package vosor.server.account.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** Email đăng nhập được lưu và tra cứu ở dạng chuẩn hóa, để không phân biệt hoa thường. */
public final class EmailAddress {

	private static final Pattern DOMAIN = Pattern.compile("[a-z0-9.-]{1,100}");

	private EmailAddress() {
	}

	public static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

	/** Dạng che bớt để ghi log, ví dụ {@code cl***@example.com}; chuỗi không phải email thì che toàn bộ. */
	public static String mask(String email) {
		int at = email.lastIndexOf('@');
		if (at < 1 || !DOMAIN.matcher(email.substring(at + 1)).matches()) {
			return "***";
		}
		// Bỏ ký tự điều khiển để không chèn được dòng log giả
		String visible = email.substring(0, Math.min(2, at)).replaceAll("[^a-z0-9._+-]", "?");
		return visible + "***" + email.substring(at);
	}

}

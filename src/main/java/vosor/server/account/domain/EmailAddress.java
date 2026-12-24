package vosor.server.account.domain;

import java.util.Locale;

/** Email đăng nhập được lưu và tra cứu ở dạng chuẩn hóa, để không phân biệt hoa thường. */
public final class EmailAddress {

	private EmailAddress() {
	}

	public static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

}

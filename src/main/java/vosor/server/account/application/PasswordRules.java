package vosor.server.account.application;

import org.springframework.http.HttpStatus;

import vosor.server.account.domain.PasswordPolicy;
import vosor.server.common.BusinessException;

/** Từ chối mật khẩu mới không đạt {@link PasswordPolicy}. */
final class PasswordRules {

	private PasswordRules() {
	}

	static void check(String password) {
		if (!PasswordPolicy.isStrong(password)) {
			// MSG 4
			throw invalid("Mật khẩu phải có ít nhất 8 ký tự, gồm cả chữ và số.");
		}
		if (PasswordPolicy.isTooLong(password)) {
			// MSG 2; ký tự có dấu chiếm nhiều hơn 1 byte
			throw invalid("Mật khẩu không được vượt quá %d ký tự (chữ có dấu tính là 2–3 ký tự)."
					.formatted(PasswordPolicy.MAX_BYTES));
		}
	}

	private static BusinessException invalid(String message) {
		return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PASSWORD", message);
	}

}

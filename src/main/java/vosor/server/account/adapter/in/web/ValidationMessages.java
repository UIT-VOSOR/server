package vosor.server.account.adapter.in.web;

/** Thông điệp kiểm tra dữ liệu theo danh sách MSG của SRS. */
final class ValidationMessages {

	/** MSG 1. */
	static final String REQUIRED = LoginRequest.REQUIRED;

	/** MSG 2; {@code {max}} do Bean Validation thay. */
	static final String TOO_LONG = "Không được vượt quá {max} ký tự.";

	/** MSG 3. */
	static final String INVALID_EMAIL = "Email không hợp lệ.";

	/** Chặt hơn mặc định của {@code @Email}: tên miền phải có dấu chấm. */
	static final String EMAIL_PATTERN = "[^@]+@[^@]+\\.[^@.]+";

	private ValidationMessages() {
	}

}

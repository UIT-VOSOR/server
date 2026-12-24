package vosor.server.portfolio.adapter.in.web;

/** Thông điệp kiểm tra dữ liệu theo danh sách MSG của SRS, và giới hạn dùng chung của Proposal, Package. */
final class ValidationMessages {

	/** MSG 1. */
	static final String REQUIRED = "Vui lòng nhập đầy đủ các trường bắt buộc.";

	/** MSG 2; {@code {max}} do Bean Validation thay. */
	static final String TOO_LONG = "Không được vượt quá {max} ký tự.";

	/** MSG 24. */
	static final String NOT_POSITIVE = "Phải là số lớn hơn 0.";

	static final String NOT_WHOLE_VND = "Số tiền phải là số nguyên, tối đa {integer} chữ số.";

	static final String TOO_MANY = "Không được vượt quá {max} mục.";

	/** Số chữ số của cột tiền trong CSDL. */
	static final int MONEY_DIGITS = 15;

	/** Số trường tùy biến, hoặc số hiện vật, tối đa của một Proposal/Package (quyết định D-07). */
	static final int MAX_ROWS = 100;

	private ValidationMessages() {
	}

}

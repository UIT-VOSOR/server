package vosor.server.negotiate.adapter.in.web;

final class ValidationMessages {

	/** MSG 1. */
	static final String REQUIRED = "Vui lòng nhập đầy đủ các trường bắt buộc.";

	/** MSG 2; {@code {max}} do Bean Validation thay. */
	static final String TOO_LONG = "Không được vượt quá {max} ký tự.";

	/** MSG 24. */
	static final String NOT_POSITIVE = "Phải là số lớn hơn 0.";

	private ValidationMessages() {
	}

}

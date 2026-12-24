package vosor.server.account;

/**
 * Nội dung cảnh cáo do Quản trị viên nhập (BR34).
 *
 * @param message lời cảnh cáo, hiển thị công khai trên portfolio
 * @param durationDays thời hạn tính bằng ngày
 */
public record WarningNotice(String message, int durationDays) {

	public static final int MIN_DAYS = 7;

	/** Tối đa một năm (quyết định D-15). */
	public static final int MAX_DAYS = 365;

	/** MSG 32. */
	public static final String TOO_SHORT = "Thời hạn cảnh cáo phải tối thiểu 7 ngày.";

	public static final String TOO_LONG = "Thời hạn cảnh cáo tối đa 365 ngày.";

	public WarningNotice {
		if (message.isBlank()) {
			throw new IllegalArgumentException("Thiếu lời cảnh cáo");
		}
		if (durationDays < MIN_DAYS || durationDays > MAX_DAYS) {
			throw new IllegalArgumentException("Thời hạn cảnh cáo không hợp lệ: " + durationDays);
		}
		message = message.strip();
	}

}

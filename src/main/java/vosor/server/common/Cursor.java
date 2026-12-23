package vosor.server.common;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;

import org.springframework.http.HttpStatus;

/**
 * Vị trí trong danh sách phân trang theo con trỏ: khóa sắp xếp {@code (created_at, id)} của bản ghi cuối trang trước.
 *
 * <p>Client chỉ thấy chuỗi mờ do {@link #encode()} sinh ra và gửi lại nguyên vẹn; không được tự tạo hay phân tích.
 *
 * @param createdAt {@code created_at} của bản ghi
 * @param id {@code id} của bản ghi, phân định các bản ghi trùng {@code created_at}
 */
public record Cursor(Instant createdAt, long id) {

	/** Mã lỗi khi client gửi con trỏ sai. */
	public static final String INVALID_CURSOR = "INVALID_CURSOR";

	private static final String SEPARATOR = "|";

	/** Chuỗi con trỏ gửi cho client (Base64 URL-safe, không padding). */
	public String encode() {
		String raw = createdAt + SEPARATOR + id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * Đọc lại chuỗi do {@link #encode()} sinh ra.
	 *
	 * @throws BusinessException 400 {@value #INVALID_CURSOR} nếu chuỗi không hợp lệ
	 */
	public static Cursor decode(String value) {
		try {
			String raw = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
			int separator = raw.lastIndexOf(SEPARATOR);
			if (separator < 0) {
				throw invalid();
			}
			return new Cursor(Instant.parse(raw.substring(0, separator)), Long.parseLong(raw.substring(separator + 1)));
		}
		catch (IllegalArgumentException | DateTimeParseException ex) {
			throw invalid();
		}
	}

	private static BusinessException invalid() {
		return new BusinessException(HttpStatus.BAD_REQUEST, INVALID_CURSOR, "Con trỏ phân trang không hợp lệ");
	}

}

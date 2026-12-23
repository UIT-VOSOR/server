package vosor.server.common;

import java.util.List;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

/**
 * Một trang của danh sách phân trang theo con trỏ. JSON trả về client:
 *
 * <pre>
 * { "content": [ ... ], "nextCursor": "MjAyNi0xMi0yM1QxMDowMDowMFp8NDI" }
 * </pre>
 *
 * @param content các phần tử của trang
 * @param nextCursor gửi lại qua {@code ?cursor=} để lấy trang sau; {@code null} khi đã là trang cuối
 */
public record CursorPage<T>(List<T> content, @Nullable String nextCursor) {

	public CursorPage {
		content = List.copyOf(content);
	}

	/**
	 * Dựng trang từ các bản ghi đã đọc theo {@link CursorPageRequest#fetchSize()}.
	 *
	 * @param rows bản ghi theo thứ tự {@code created_at desc, id desc}, tối đa {@code request.fetchSize()} bản
	 * @param request yêu cầu đã dùng để đọc
	 * @param cursorOf khóa {@code (created_at, id)} của một bản ghi
	 */
	public static <T> CursorPage<T> of(List<T> rows, CursorPageRequest request, Function<? super T, Cursor> cursorOf) {
		if (rows.size() <= request.size()) {
			return new CursorPage<>(rows, null);
		}
		List<T> content = rows.subList(0, request.size());
		return new CursorPage<>(content, cursorOf.apply(content.getLast()).encode());
	}

	/** Đổi kiểu phần tử, ví dụ từ entity sang DTO; giữ nguyên con trỏ. */
	public <R> CursorPage<R> map(Function<? super T, ? extends R> mapper) {
		return new CursorPage<>(content.stream().<R>map(mapper).toList(), nextCursor);
	}

}

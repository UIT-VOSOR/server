package vosor.server.common;

import org.jspecify.annotations.Nullable;

/**
 * Yêu cầu một trang của danh sách phân trang theo con trỏ {@code (created_at, id)}, dùng cho API người dùng.
 * API quản trị ({@link ApiPaths#ADMIN_V1}) dùng {@code Pageable} ({@code page}, {@code size}, {@code sort}).
 *
 * <p>Controller khai báo tham số kiểu này; giá trị lấy từ query {@code ?cursor=...&size=...}:
 *
 * <pre>{@code
 * @GetMapping
 * CursorPage<PostDto> list(CursorPageRequest page) { ... }
 * }</pre>
 *
 * <p>Repository đọc {@link #fetchSize()} bản ghi (thêm một bản để biết còn trang sau), mới nhất trước:
 *
 * <pre>{@code
 * where (cast(:createdAt as timestamptz) is null or (created_at, id) < (:createdAt, :id))
 * order by created_at desc, id desc
 * limit :fetchSize
 * }</pre>
 *
 * (SQL thuần; cần {@code cast} vì PostgreSQL không suy ra được kiểu của tham số chỉ dùng trong {@code is null}),
 * rồi gọi {@link CursorPage#of} để dựng trang. Bộ lọc quyền xem ({@link VisibilityFilter}, BR05) phải áp vào truy vấn này, trước {@code limit}.
 *
 * @param after vị trí bản ghi cuối trang trước; {@code null} là trang đầu
 * @param size số bản ghi tối đa của trang, từ 1 đến {@link #MAX_SIZE}
 */
public record CursorPageRequest(@Nullable Cursor after, int size) {

	public static final int DEFAULT_SIZE = 20;

	public static final int MAX_SIZE = 100;

	public CursorPageRequest {
		if (size < 1 || size > MAX_SIZE) {
			throw new IllegalArgumentException("size phải từ 1 đến " + MAX_SIZE + ": " + size);
		}
	}

	/** Trang đầu với kích thước mặc định. */
	public static CursorPageRequest first() {
		return new CursorPageRequest(null, DEFAULT_SIZE);
	}

	/** Số bản ghi cần đọc từ CSDL: {@code size + 1}, bản thừa cho biết còn trang sau. */
	public int fetchSize() {
		return size + 1;
	}

}

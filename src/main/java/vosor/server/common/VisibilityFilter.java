package vosor.server.common;

import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc quyền xem (BR05) cho truy vấn, cùng quy tắc với {@link Viewer#canView}. Phải nằm trong truy vấn, trước khi phân
 * trang; không lọc lại danh sách đã đọc, vì trang sẽ thiếu phần tử.
 *
 * <p>JPA:
 *
 * <pre>{@code
 * posts.findAll(notDeleted().and(VisibilityFilter.specification(viewer, "visibility", "authorAccountId")))
 * }</pre>
 *
 * <p>SQL thuần (tìm kiếm, phân trang theo con trỏ), không đặt tham số nào khác trùng tên {@code :viewerLevels},
 * {@code :viewerAccountId}:
 *
 * <pre>{@code
 * jdbc.sql("select ... from posts p where p.deleted_at is null and "
 *         + VisibilityFilter.sql("p.visibility", "p.author_account_id") + " order by ... limit :fetchSize")
 *     .params(VisibilityFilter.sqlParams(viewer))
 *     .param("fetchSize", page.fetchSize())
 * }</pre>
 */
public final class VisibilityFilter {

	/** Không có tài khoản nào mang id này: cột identity bắt đầu từ 1. */
	private static final long NO_ACCOUNT = -1;

	private static final Pattern COLUMN = Pattern.compile("[a-z_][a-z0-9_]*(\\.[a-z_][a-z0-9_]*)?");

	private VisibilityFilter() {
	}

	/**
	 * @param visibilityAttribute thuộc tính kiểu {@link Visibility} của entity
	 * @param ownerAttribute thuộc tính chứa id tài khoản chủ nội dung
	 */
	public static <T> Specification<T> specification(Viewer viewer, String visibilityAttribute,
			String ownerAttribute) {
		return (root, query, builder) -> builder.or(root.get(visibilityAttribute).in(viewer.visibleLevels()),
				builder.equal(root.get(ownerAttribute), ownerId(viewer)));
	}

	/** Điều kiện SQL, đã có ngoặc bao ngoài; tên cột là hằng trong mã nguồn, không lấy từ request. */
	public static String sql(String visibilityColumn, String ownerColumn) {
		return "(%s = any(cast(:viewerLevels as visibility[])) or %s = :viewerAccountId)"
				.formatted(requireColumn(visibilityColumn), requireColumn(ownerColumn));
	}

	/** Tham số đi kèm {@link #sql}. */
	public static Map<String, Object> sqlParams(Viewer viewer) {
		String levels = viewer.visibleLevels().stream().map(Enum::name).collect(Collectors.joining(",", "{", "}"));
		return Map.of("viewerLevels", levels, "viewerAccountId", ownerId(viewer));
	}

	private static long ownerId(Viewer viewer) {
		Long accountId = viewer.accountId();
		return accountId != null ? accountId : NO_ACCOUNT;
	}

	private static String requireColumn(String column) {
		if (!COLUMN.matcher(column).matches()) {
			throw new IllegalArgumentException("Tên cột không hợp lệ: " + column);
		}
		return column;
	}

}

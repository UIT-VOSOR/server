package vosor.server.common;

import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

/** Phần dùng chung của các danh sách quản trị viết bằng SQL, phân trang theo {@code page}, {@code size}, {@code sort}. */
public final class SqlListQuery {

	private SqlListQuery() {
	}

	/**
	 * Mệnh đề {@code order by}; luôn thêm id ở cuối để thứ tự giữa các trang ổn định.
	 *
	 * @param columns cột SQL theo tên thuộc tính được phép sắp xếp; tên khác bị từ chối (400), nên không chèn được SQL
	 */
	public static String orderBy(Sort sort, Map<String, String> columns, String idColumn) {
		StringBuilder sql = new StringBuilder(" order by ");
		Sort.Direction last = Sort.Direction.DESC;
		for (Sort.Order order : sort) {
			String column = columns.get(order.getProperty());
			if (column == null) {
				throw new BusinessException(HttpStatus.BAD_REQUEST, "BAD_REQUEST",
						"Không thể sắp xếp theo thuộc tính '%s'".formatted(order.getProperty()));
			}
			last = order.getDirection();
			sql.append(column).append(' ').append(last.name()).append(", ");
		}
		return sql.append(idColumn).append(' ').append(last.name()).toString();
	}

	/** Điều kiện cột chứa từ khóa, không phân biệt hoa thường và dấu; tham số tạo bằng {@link #containsPattern}. */
	public static String contains(String column, String param) {
		return "lower(unaccent(%s)) like lower(unaccent(normalize(cast(:%s as text), NFC)))".formatted(column, param);
	}

	/** Mẫu {@code like} chứa từ khóa, các ký tự đặc biệt được hiểu theo nghĩa đen. */
	public static String containsPattern(String keyword) {
		return "%" + keyword.strip().replaceAll("([\\\\%_])", "\\\\$1") + "%";
	}

}

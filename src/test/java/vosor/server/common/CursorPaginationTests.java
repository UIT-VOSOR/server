package vosor.server.common;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kiểu dùng chung cho phân trang theo con trỏ: {@link Cursor}, {@link CursorPageRequest}, {@link CursorPage}.
 */
class CursorPaginationTests {

	@Test
	void cursorRoundTripsWithMicrosecondPrecision() {
		Cursor cursor = new Cursor(Instant.parse("2026-12-23T10:15:30.123456Z"), 42);

		assertThat(Cursor.decode(cursor.encode())).isEqualTo(cursor);
	}

	@Test
	void cursorIsUrlSafe() {
		assertThat(new Cursor(Instant.parse("2026-12-23T10:15:30Z"), Long.MAX_VALUE).encode())
				.matches("[A-Za-z0-9_-]+");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "%%%", "aGVsbG8", "eHx5", "MjAyNi0xMi0yM1QxMDoxNTozMFp8YWJj" })
	void invalidCursorIsBusinessError(String value) {
		assertThatThrownBy(() -> Cursor.decode(value))
				.isInstanceOfSatisfying(BusinessException.class, ex -> {
					assertThat(ex.getCode()).isEqualTo(Cursor.INVALID_CURSOR);
					assertThat(ex.getStatus().value()).isEqualTo(400);
				});
	}

	@Test
	void requestRejectsSizeOutOfRange() {
		assertThatIllegalArgumentException().isThrownBy(() -> new CursorPageRequest(null, 0));
		assertThatIllegalArgumentException().isThrownBy(() -> new CursorPageRequest(null, 101));
		assertThat(CursorPageRequest.first().fetchSize()).isEqualTo(CursorPageRequest.DEFAULT_SIZE + 1);
	}

	@Test
	void pageHasNextCursorOnlyWhenExtraRowWasFetched() {
		CursorPageRequest request = new CursorPageRequest(null, 2);
		List<Cursor> rows = List.of(cursor(3), cursor(2), cursor(1));

		CursorPage<Cursor> full = CursorPage.of(rows, request, row -> row);
		assertThat(full.content()).containsExactly(cursor(3), cursor(2));
		assertThat(Cursor.decode(full.nextCursor())).isEqualTo(cursor(2));

		CursorPage<Cursor> last = CursorPage.of(rows.subList(0, 2), request, row -> row);
		assertThat(last.content()).hasSize(2);
		assertThat(last.nextCursor()).isNull();
	}

	@Test
	void mapKeepsCursor() {
		CursorPage<Cursor> page = CursorPage.of(List.of(cursor(2), cursor(1)), new CursorPageRequest(null, 1),
				row -> row);

		CursorPage<Long> mapped = page.map(Cursor::id);

		assertThat(mapped.content()).containsExactly(2L);
		assertThat(mapped.nextCursor()).isEqualTo(page.nextCursor());
	}

	private static Cursor cursor(long id) {
		return new Cursor(Instant.parse("2026-12-23T00:00:00Z").plusSeconds(id), id);
	}

}

package vosor.server.common;

import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Ma trận quyền xem BR05 cho từng loại người xem. */
class ViewerTests {

	static final long OWNER = 5;

	/** Cột: người xem, xem được PUBLIC, VERIFIED_ONLY, ONLY_ME của tài khoản {@link #OWNER}. */
	@ParameterizedTest
	@CsvSource({ "GUEST,true,false,false", "UNVERIFIED,true,false,false", "WARNED_VERIFIED,true,true,false",
			"VERIFIED,true,true,false", "OWNER_UNVERIFIED,true,true,true", "OWNER_VERIFIED,true,true,true",
			"BLOCKED_VERIFIED,true,false,false", "BLOCKED_OWNER,true,false,false", "ADMIN,true,true,true" })
	void appliesVisibilityMatrix(SampleViewer sample, boolean seesPublic, boolean seesVerifiedOnly,
			boolean seesOnlyMe) {
		Viewer viewer = sample.viewer(OWNER, 6);

		assertThat(Stream.of(Visibility.values()).map(level -> viewer.canView(level, OWNER)))
				.containsExactly(seesPublic, seesVerifiedOnly, seesOnlyMe);
	}

	/** Id của admins và accounts có thể trùng nhau, nên Quản trị viên không bao giờ được coi là chủ nội dung. */
	@ParameterizedTest
	@EnumSource(names = { "GUEST", "BLOCKED_OWNER", "ADMIN" })
	void hasNoOwnContent(SampleViewer sample) {
		assertThat(sample.viewer(OWNER, 6).accountId()).isNull();
	}

}

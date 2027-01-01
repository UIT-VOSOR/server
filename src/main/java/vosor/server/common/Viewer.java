package vosor.server.common;

import java.util.EnumSet;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * Người đang xem, dùng để áp quyền xem (BR05) ở mọi kênh: REST, STOMP, tìm kiếm, gợi ý, trợ lý AI, video.
 *
 * <p>Một nội dung xem được khi quyền xem của nó nằm trong {@link #visibleLevels()}, hoặc người xem là chủ nội dung:
 * <ul>
 * <li>Khách và tài khoản bị chặn: chỉ {@code PUBLIC}. Tài khoản bị chặn không được tính là chủ nội dung (BR15).</li>
 * <li>Tổ chức: {@code PUBLIC} và nội dung của mình; thêm {@code VERIFIED_ONLY} nếu đang Verified.</li>
 * <li>Quản trị viên: mọi nội dung (UC38).</li>
 * </ul>
 *
 * <p>Controller khai báo tham số {@code Viewer viewer}. Lọc danh sách bằng {@link VisibilityFilter}; kiểm tra một đối
 * tượng bằng {@link #canView}, không xem được thì trả 404 ({@link ResourceNotFoundException}) để không lộ đối tượng.
 *
 * <p>Đây là ảnh chụp tại thời điểm xác thực. Kết nối sống lâu (STOMP) phải đọc lại bằng
 * {@link SessionAuthenticator#findActive} ở mỗi lần kiểm tra, không giữ lại đối tượng này.
 *
 * <p>Các điều kiện khác (đã xóa, trạng thái phiên Present) do module sở hữu bảng tự lọc.
 */
public final class Viewer {

	private static final Viewer GUEST = new Viewer(EnumSet.of(Visibility.PUBLIC), null);

	private static final Viewer ADMIN = new Viewer(EnumSet.allOf(Visibility.class), null);

	private final Set<Visibility> visibleLevels;

	private final @Nullable Long accountId;

	private Viewer(Set<Visibility> visibleLevels, @Nullable Long accountId) {
		this.visibleLevels = Set.copyOf(visibleLevels);
		this.accountId = accountId;
	}

	/** @param user người dùng đã xác thực; {@code null} là Khách */
	public static Viewer of(@Nullable AuthenticatedUser user) {
		if (user == null || user.isBlocked()) {
			return GUEST;
		}
		if (user.role() == UserRole.ADMIN) {
			return ADMIN;
		}
		return new Viewer(user.verified() ? EnumSet.of(Visibility.PUBLIC, Visibility.VERIFIED_ONLY)
				: EnumSet.of(Visibility.PUBLIC), user.id());
	}

	public boolean canView(Visibility visibility, long ownerAccountId) {
		return visibleLevels.contains(visibility) || (accountId != null && accountId == ownerAccountId);
	}

	/** Các mức quyền xem thấy được bất kể ai là chủ nội dung. */
	public Set<Visibility> visibleLevels() {
		return visibleLevels;
	}

	/** Tài khoản tổ chức được xem nội dung của chính mình; {@code null} với Khách, tài khoản bị chặn, Quản trị viên. */
	public @Nullable Long accountId() {
		return accountId;
	}

	@Override
	public String toString() {
		return "Viewer[visibleLevels=%s, accountId=%s]".formatted(visibleLevels, accountId);
	}

}

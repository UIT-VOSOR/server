package vosor.server.common;

import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;

/**
 * Người dùng của request hiện tại, đọc lại từ CSDL ở mỗi request. Controller nhận qua
 * {@code @AuthenticationPrincipal AuthenticatedUser user}.
 *
 * <p>Ba lớp kiểm tra ở API ghi:
 * <ul>
 * <li>Vai trò: {@code @PreAuthorize("hasRole('SPONSOR')")}.</li>
 * <li>Quyền sở hữu: {@link #requireOwner(long)} với tài khoản sở hữu đối tượng.</li>
 * <li>Trạng thái tài khoản: tài khoản bị chặn không được cấp vai trò nào, nên bị từ chối ở mọi endpoint cần vai
 * trò.</li>
 * </ul>
 *
 * <p>Quyền xem nội dung (BR05) dùng {@link Viewer}.
 *
 * @param id id trong {@code accounts}, hoặc trong {@code admins} nếu {@code role} là {@link UserRole#ADMIN}
 * @param status trạng thái tài khoản; {@code null} với Quản trị viên
 * @param verified tổ chức đang có tick xanh Verified; luôn {@code false} với Quản trị viên
 * @param sessionId id trong {@code login_sessions}
 */
public record AuthenticatedUser(long id, UserRole role, @Nullable AccountStatus status, boolean verified,
		long sessionId) {

	public boolean isBlocked() {
		return status == AccountStatus.BLOCKED;
	}

	/**
	 * Người dùng có phải tài khoản tổ chức {@code accountId} không. Luôn sai với Quản trị viên, vì id của
	 * {@code admins} và {@code accounts} có thể trùng nhau.
	 */
	public boolean isOwner(long accountId) {
		return role != UserRole.ADMIN && id == accountId;
	}

	/** Từ chối (403) nếu người dùng không phải tài khoản sở hữu đối tượng. */
	public void requireOwner(long accountId) {
		if (!isOwner(accountId)) {
			throw new AccessDeniedException("Không sở hữu đối tượng");
		}
	}

}

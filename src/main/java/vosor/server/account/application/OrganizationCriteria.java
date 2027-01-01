package vosor.server.account.application;

import org.jspecify.annotations.Nullable;

import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;

/**
 * Tiêu chí lọc tổ chức của Quản trị viên; tiêu chí để trống thì không áp dụng.
 *
 * @param keyword có trong tên tổ chức hoặc email
 */
public record OrganizationCriteria(@Nullable String keyword, @Nullable UserRole type,
		@Nullable AccountStatus status, @Nullable Boolean verified) {
}

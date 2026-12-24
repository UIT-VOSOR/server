package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.common.AccountStatus;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.UserRole;

record CurrentUserResponse(
		@Schema(description = "Id tài khoản tổ chức, hoặc id Quản trị viên nếu role = ADMIN") long id,
		UserRole role,
		@Schema(description = "Trạng thái tài khoản tổ chức; BLOCKED chỉ có quyền như Khách. Null với Quản trị viên")
		@Nullable AccountStatus status) {

	static CurrentUserResponse of(AuthenticatedUser user) {
		return new CurrentUserResponse(user.id(), user.role(), user.status());
	}

}

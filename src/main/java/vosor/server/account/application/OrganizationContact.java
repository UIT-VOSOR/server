package vosor.server.account.application;

import org.jspecify.annotations.Nullable;

import vosor.server.common.TextInput;

/** Phương thức liên lạc và mô tả, chung cho hai loại tổ chức. */
public record OrganizationContact(@Nullable String phone, @Nullable String email, @Nullable String description) {

	public OrganizationContact {
		phone = TextInput.blankToNull(phone);
		email = TextInput.blankToNull(email);
		description = TextInput.blankToNull(description);
	}

}

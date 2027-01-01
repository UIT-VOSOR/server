package vosor.server.account.application;

import org.jspecify.annotations.Nullable;

import vosor.server.common.TextInput;

/** Thông tin chỉ có ở portfolio Volunteer. */
public record VolunteerDetails(@Nullable Integer foundedYear, @Nullable String university, @Nullable String faculty) {

	public VolunteerDetails {
		university = TextInput.blankToNull(university);
		faculty = TextInput.blankToNull(faculty);
	}

}

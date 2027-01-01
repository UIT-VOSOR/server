package vosor.server.account.application;

import org.jspecify.annotations.Nullable;

import vosor.server.common.TextInput;

/** Thông tin chỉ có ở portfolio Sponsor. */
public record SponsorDetails(@Nullable String taxCode, @Nullable String address) {

	public SponsorDetails {
		taxCode = TextInput.blankToNull(taxCode);
		address = TextInput.blankToNull(address);
	}

}

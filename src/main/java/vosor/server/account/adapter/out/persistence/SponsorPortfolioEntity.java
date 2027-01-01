package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import vosor.server.account.application.SponsorDetails;

/** Bảng {@code sponsor_portfolios}. */
@Entity
@Table(name = "sponsor_portfolios")
class SponsorPortfolioEntity extends PortfolioEntity {

	private String companyName;

	private @Nullable String taxCode;

	private @Nullable String address;

	protected SponsorPortfolioEntity() {
	}

	SponsorPortfolioEntity(long accountId, String companyName, Instant now) {
		super(accountId, now);
		this.companyName = companyName;
	}

	@Override
	String getName() {
		return companyName;
	}

	SponsorDetails getDetails() {
		return new SponsorDetails(taxCode, address);
	}

	void update(String companyName, SponsorDetails details) {
		this.companyName = companyName;
		this.taxCode = details.taxCode();
		this.address = details.address();
	}

}

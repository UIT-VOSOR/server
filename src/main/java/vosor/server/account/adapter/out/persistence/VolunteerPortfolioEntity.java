package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import vosor.server.account.application.VolunteerDetails;

/** Bảng {@code volunteer_portfolios}. */
@Entity
@Table(name = "volunteer_portfolios")
class VolunteerPortfolioEntity extends PortfolioEntity {

	private String orgName;

	private @Nullable Short foundedYear;

	private @Nullable String university;

	private @Nullable String faculty;

	protected VolunteerPortfolioEntity() {
	}

	VolunteerPortfolioEntity(long accountId, String orgName, Instant now) {
		super(accountId, now);
		this.orgName = orgName;
	}

	@Override
	String getName() {
		return orgName;
	}

	VolunteerDetails getDetails() {
		return new VolunteerDetails(foundedYear != null ? foundedYear.intValue() : null, university, faculty);
	}

	void update(String orgName, VolunteerDetails details) {
		this.orgName = orgName;
		Integer year = details.foundedYear();
		this.foundedYear = year != null ? year.shortValue() : null;
		this.university = details.university();
		this.faculty = details.faculty();
	}

}

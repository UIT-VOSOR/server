package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import org.jspecify.annotations.Nullable;

import vosor.server.account.application.OrganizationContact;

/** Các cột chung của {@code volunteer_portfolios} và {@code sponsor_portfolios}. */
@MappedSuperclass
abstract class PortfolioEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long accountId;

	private @Nullable String contactPhone;

	private @Nullable String contactEmail;

	private @Nullable String description;

	/** Khóa của file trong kho lưu trữ, không phải URL: bucket riêng tư, URL có chữ ký được cấp khi đọc. */
	@Column(name = "logo_url")
	private @Nullable String logoKey;

	private Instant createdAt;

	private Instant updatedAt;

	protected PortfolioEntity() {
	}

	PortfolioEntity(long accountId, Instant now) {
		this.accountId = accountId;
		this.createdAt = now;
		this.updatedAt = now;
	}

	abstract String getName();

	OrganizationContact getContact() {
		return new OrganizationContact(contactPhone, contactEmail, description);
	}

	@Nullable String getLogoKey() {
		return logoKey;
	}

	void update(OrganizationContact contact, Instant now) {
		this.contactPhone = contact.phone();
		this.contactEmail = contact.email();
		this.description = contact.description();
		this.updatedAt = now;
	}

	/** Trả về khóa của logo cũ. */
	@Nullable String replaceLogo(@Nullable String logoKey, Instant now) {
		String previous = this.logoKey;
		this.logoKey = logoKey;
		this.updatedAt = now;
		return previous;
	}

}

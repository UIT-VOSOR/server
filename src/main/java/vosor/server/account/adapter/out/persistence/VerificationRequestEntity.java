package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import vosor.server.account.VerificationStatus;
import vosor.server.account.application.VerificationRequestDetails;

/** Bảng {@code verification_requests}. */
@Entity
@Table(name = "verification_requests")
class VerificationRequestEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "account_id")
	private AccountEntity account;

	private @Nullable String message;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.NAMED_ENUM)
	private VerificationStatus status;

	private @Nullable Long reviewedBy;

	private @Nullable Instant reviewedAt;

	private @Nullable String denyReason;

	private Instant createdAt;

	protected VerificationRequestEntity() {
	}

	VerificationRequestEntity(AccountEntity account, @Nullable String message, Instant createdAt) {
		this.account = account;
		this.message = message;
		this.status = VerificationStatus.PENDING;
		this.createdAt = createdAt;
	}

	VerificationRequestDetails toDetails() {
		return new VerificationRequestDetails(id, account.getId(), account.getEmail(), message, status, denyReason,
				createdAt, reviewedAt);
	}

}

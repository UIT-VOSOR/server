package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

/** Bảng {@code login_sessions}: đúng một trong {@code accountId}, {@code adminId} có giá trị. */
@Entity
@Table(name = "login_sessions")
class LoginSessionEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private @Nullable Long accountId;

	private @Nullable Long adminId;

	private Instant createdAt;

	private Instant expiresAt;

	protected LoginSessionEntity() {
	}

	LoginSessionEntity(@Nullable Long accountId, @Nullable Long adminId, Instant createdAt, Instant expiresAt) {
		this.accountId = accountId;
		this.adminId = adminId;
		this.createdAt = createdAt;
		this.expiresAt = expiresAt;
	}

	Long getId() {
		return id;
	}

}

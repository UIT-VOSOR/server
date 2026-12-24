package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import vosor.server.account.domain.AccountType;
import vosor.server.common.AccountStatus;

/** Bảng {@code accounts}; mới ánh xạ các cột cần cho đăng nhập. */
@Entity
@Table(name = "accounts")
class AccountEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String email;

	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.NAMED_ENUM)
	private AccountType accountType;

	private @Nullable Instant emailVerifiedAt;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.NAMED_ENUM)
	private AccountStatus status;

	@Column(name = "is_verified")
	private boolean verified;

	protected AccountEntity() {
	}

	Long getId() {
		return id;
	}

	String getPasswordHash() {
		return passwordHash;
	}

	@Nullable Instant getEmailVerifiedAt() {
		return emailVerifiedAt;
	}

}

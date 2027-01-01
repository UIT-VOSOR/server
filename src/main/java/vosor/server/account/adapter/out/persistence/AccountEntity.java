package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

import vosor.server.account.domain.AccountType;
import vosor.server.common.AccountStatus;

/**
 * Bảng {@code accounts}, kèm lĩnh vực của tổ chức ({@code account_fields}).
 *
 * <p>Chỉ ghi cột đã đổi: {@code status}, {@code is_verified} còn được đổi bằng SQL khi cảnh cáo, chặn, thu hồi Verified.
 */
@Entity
@DynamicUpdate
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

	private @Nullable Instant verifiedAt;

	private Instant createdAt;

	private Instant updatedAt;

	@ElementCollection
	@CollectionTable(name = "account_fields", joinColumns = @JoinColumn(name = "account_id"))
	@Column(name = "field_id")
	private Set<Long> fieldIds = new HashSet<>();

	protected AccountEntity() {
	}

	AccountEntity(String email, String passwordHash, AccountType accountType, Instant now) {
		this.email = email;
		this.passwordHash = passwordHash;
		this.accountType = accountType;
		this.status = AccountStatus.NORMAL;
		this.createdAt = now;
		this.updatedAt = now;
	}

	Long getId() {
		return id;
	}

	String getEmail() {
		return email;
	}

	String getPasswordHash() {
		return passwordHash;
	}

	AccountType getAccountType() {
		return accountType;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

	@Nullable Instant getEmailVerifiedAt() {
		return emailVerifiedAt;
	}

	AccountStatus getStatus() {
		return status;
	}

	boolean isVerified() {
		return verified;
	}

	Set<Long> getFieldIds() {
		return fieldIds;
	}

	void markEmailVerified(Instant now) {
		this.emailVerifiedAt = now;
		this.updatedAt = now;
	}

	void changePasswordHash(String passwordHash, Instant now) {
		this.passwordHash = passwordHash;
		this.updatedAt = now;
	}

	void markVerified(Instant now) {
		this.verified = true;
		this.verifiedAt = now;
		this.updatedAt = now;
	}

	void replaceFields(Set<Long> fieldIds) {
		this.fieldIds.retainAll(fieldIds);
		this.fieldIds.addAll(fieldIds);
	}

}

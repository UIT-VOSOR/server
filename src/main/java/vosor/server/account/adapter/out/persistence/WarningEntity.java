package vosor.server.account.adapter.out.persistence;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.jspecify.annotations.Nullable;

/** Bảng {@code warnings}; mới ánh xạ các cột hiển thị trên portfolio (BR35), chỉ để đọc. */
@Entity
@Immutable
@Table(name = "warnings")
class WarningEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long accountId;

	private String message;

	private Instant startedAt;

	private Instant expiresAt;

	private @Nullable Instant removedAt;

	protected WarningEntity() {
	}

	String getMessage() {
		return message;
	}

	Instant getStartedAt() {
		return startedAt;
	}

	Instant getExpiresAt() {
		return expiresAt;
	}

	@Nullable Instant getRemovedAt() {
		return removedAt;
	}

}

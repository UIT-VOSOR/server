package vosor.server.account.adapter.out.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Bảng {@code admins}; mới ánh xạ các cột cần cho đăng nhập. */
@Entity
@Table(name = "admins")
class AdminEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String email;

	private String passwordHash;

	protected AdminEntity() {
	}

	Long getId() {
		return id;
	}

	String getPasswordHash() {
		return passwordHash;
	}

}

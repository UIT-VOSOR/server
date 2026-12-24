package vosor.server.account.application.port;

import java.time.Instant;
import java.util.Optional;

/** Thông tin đăng nhập của tổ chức ({@code accounts}) và Quản trị viên ({@code admins}); email đã chuẩn hóa. */
public interface CredentialRepository {

	Optional<AccountCredential> findAccount(String email);

	Optional<AdminCredential> findAdmin(String email);

	record AccountCredential(long id, String passwordHash, boolean emailVerified, Instant registeredAt) {
	}

	record AdminCredential(long id, String passwordHash) {
	}

}

package vosor.server.account.application.port;

import java.time.Instant;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import vosor.server.account.domain.AccountType;

/** Tài khoản tổ chức ({@code accounts}); email đã chuẩn hóa. */
public interface AccountRepository {

	/**
	 * Tạo tài khoản cùng portfolio tương ứng với loại tổ chức, và trả về id.
	 *
	 * @throws org.springframework.dao.DataIntegrityViolationException nếu một request đồng thời vừa dùng email này
	 */
	long create(String email, String passwordHash, AccountType type, String organizationName, Instant now);

	Optional<AccountEmail> findEmail(long accountId);

	void markEmailVerified(long accountId, Instant now);

	void changePassword(long accountId, String passwordHash, Instant now);

	/** Gắn tick xanh Verified. */
	void markVerified(long accountId, Instant now);

	/**
	 * Khóa tài khoản tới hết giao dịch, để các thao tác ghi của cùng một tổ chức chạy lần lượt.
	 *
	 * @return tổ chức đang có tick xanh Verified hay không
	 */
	boolean lockAndCheckVerified(long accountId);

	/**
	 * Xóa tài khoản chưa xác thực email, đăng ký trước {@code registeredBefore} và không còn link xác thực nào hiệu lực.
	 * Giữ lại tài khoản từng bị cảnh cáo hoặc chặn.
	 *
	 * @param email chỉ xét email này; {@code null} là mọi tài khoản
	 * @return số tài khoản đã xóa
	 */
	int deleteExpiredRegistrations(@Nullable String email, Instant registeredBefore, Instant now);

	record AccountEmail(String address, boolean verified) {
	}

}

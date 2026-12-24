package vosor.server.account.application;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.application.port.LoginSessionRepository;
import vosor.server.account.application.port.SessionTokenSigner;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.SessionAuthenticator;

/** Vòng đời phiên đăng nhập (UC02-BR3). Token chỉ có giá trị khi bản ghi {@code login_sessions} còn tồn tại. */
@Service
public class SessionService implements SessionAuthenticator {

	static final Duration TIME_TO_LIVE = Duration.ofDays(7);

	private final LoginSessionRepository sessions;

	private final SessionTokenSigner signer;

	private final LoginThrottle throttle;

	SessionService(LoginSessionRepository sessions, SessionTokenSigner signer, LoginThrottle throttle) {
		this.sessions = sessions;
		this.signer = signer;
		this.throttle = throttle;
	}

	@Transactional
	IssuedSession openForAccount(long accountId) {
		Instant now = Instant.now();
		return issue(sessions.createForAccount(accountId, now, now.plus(TIME_TO_LIVE)), now);
	}

	@Transactional
	IssuedSession openForAdmin(long adminId) {
		Instant now = Instant.now();
		return issue(sessions.createForAdmin(adminId, now, now.plus(TIME_TO_LIVE)), now);
	}

	/**
	 * Đọc phiên và trạng thái tài khoản bằng một truy vấn theo khóa chính ở mỗi request. Không cache: đằng nào cũng phải
	 * kiểm tra phiên còn tồn tại, và chặn tài khoản có hiệu lực ngay ở request kế tiếp (ASR-07).
	 */
	@Override
	@Transactional(readOnly = true)
	public Optional<AuthenticatedUser> authenticate(String token) {
		Instant now = Instant.now();
		OptionalLong sessionId = signer.verify(token, now);
		return sessionId.isPresent() ? sessions.findActiveUser(sessionId.getAsLong(), now) : Optional.empty();
	}

	/** Đăng xuất: xóa phiên hiện tại, các phiên khác của người dùng giữ nguyên. */
	@Transactional
	public void close(long sessionId) {
		sessions.delete(sessionId);
	}

	/** Đăng xuất tài khoản tổ chức khỏi mọi thiết bị; dùng khi đặt lại mật khẩu (UC03-BR5). */
	@Transactional
	public void closeAllOfAccount(long accountId) {
		sessions.deleteByAccount(accountId);
	}

	/** Dọn phiên hết hạn và bộ đếm đăng nhập sai không còn hiệu lực. */
	@Transactional
	public void discardExpired() {
		Instant now = Instant.now();
		sessions.deleteExpired(now);
		throttle.discardExpired(now);
	}

	private IssuedSession issue(long sessionId, Instant now) {
		Instant expiresAt = now.plus(TIME_TO_LIVE);
		AuthenticatedUser user = sessions.findActiveUser(sessionId, now).orElseThrow();
		return new IssuedSession(user, signer.sign(sessionId, expiresAt), expiresAt, TIME_TO_LIVE);
	}

}

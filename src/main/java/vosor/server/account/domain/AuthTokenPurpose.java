package vosor.server.account.domain;

import java.time.Duration;

/** Mục đích của link dùng một lần gửi qua email, kèm thời hạn. */
public enum AuthTokenPurpose {

	/** Xác thực email khi đăng ký (UC01). */
	EMAIL_VERIFICATION(Duration.ofHours(24)),

	/** Đặt lại mật khẩu (UC03). */
	PASSWORD_RESET(Duration.ofMinutes(30));

	private final Duration timeToLive;

	AuthTokenPurpose(Duration timeToLive) {
		this.timeToLive = timeToLive;
	}

	public Duration timeToLive() {
		return timeToLive;
	}

}

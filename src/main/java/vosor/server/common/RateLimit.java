package vosor.server.common;

import java.time.Duration;

/** Các ngưỡng giới hạn tần suất (ASR-07). Mỗi ngưỡng đếm riêng theo khóa ghi ở mô tả. */
public enum RateLimit {

	/** Theo IP, chung cho đăng nhập tổ chức và Quản trị viên. */
	LOGIN(10, Duration.ofMinutes(1)),

	/** Theo email đã chuẩn hóa. */
	PASSWORD_RESET(3, Duration.ofHours(1)),

	/** Khoảng cách giữa hai lần gửi lại link xác thực email (UC01-BR9), theo email đã chuẩn hóa. */
	VERIFICATION_RESEND_INTERVAL(1, Duration.ofSeconds(60)),

	/** Số lần gửi lại link xác thực email (UC01-BR9), theo email đã chuẩn hóa. */
	VERIFICATION_RESEND(3, Duration.ofHours(1)),

	/** Theo IP, chỉ tính request chưa đăng nhập. */
	GUEST_API(100, Duration.ofMinutes(1)),

	/** Theo id tài khoản. */
	AI_ASSISTANT(10, Duration.ofMinutes(1));

	private final int permits;

	private final Duration window;

	RateLimit(int permits, Duration window) {
		this.permits = permits;
		this.window = window;
	}

	public int permits() {
		return permits;
	}

	public Duration window() {
		return window;
	}

}

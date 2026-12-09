package vosor.server.common;

import java.time.Duration;

/**
 * Chạy một lần của tác vụ định kỳ dưới khóa phân tán: khi có nhiều instance, mỗi lần chạy chỉ thực hiện trên
 * một instance. Mỗi lần chạy được ghi log và đo metric {@code vosor.scheduled.job} (tag {@code job}, {@code outcome}).
 *
 * <p>Cách dùng trong module (tác vụ nên idempotent, vì lần chạy lỗi sẽ được làm lại ở lần kế tiếp):
 *
 * <pre>{@code
 * @Scheduled(cron = "0 * * * * *", zone = "${vosor.scheduling.zone}")
 * void startDueBiddingSessions() {
 *     jobs.run("bidding.start-due-sessions", biddingService::startDueSessions);
 * }
 * }</pre>
 *
 * <p>Tên job là khóa trong bảng {@code shedlock}: duy nhất toàn hệ thống, tối đa 64 ký tự, dạng
 * {@code <module>.<tác-vụ>}.
 */
public interface ScheduledJobRunner {

	/**
	 * Chạy {@code task} với thời gian giữ khóa tối đa mặc định ({@code vosor.scheduling.default-lock-at-most-for}).
	 */
	Outcome run(String jobName, Runnable task);

	/**
	 * Chạy {@code task}, giữ khóa tối đa {@code lockAtMostFor}: nếu instance đang chạy bị dừng đột ngột, sau khoảng
	 * này instance khác mới được chạy lại. Đặt lớn hơn thời gian chạy dài nhất của tác vụ.
	 *
	 * <p>Lỗi của {@code task} không lan ra ngoài: được ghi log mức ERROR và trả về {@link Outcome#FAILED}.
	 */
	Outcome run(String jobName, Duration lockAtMostFor, Runnable task);

	/** Kết quả một lần chạy. */
	enum Outcome {

		/** Tác vụ chạy xong trên instance này. */
		COMPLETED,

		/** Không chạy vì instance khác đang giữ khóa của job. */
		SKIPPED,

		/** Tác vụ ném lỗi. */
		FAILED

	}

}

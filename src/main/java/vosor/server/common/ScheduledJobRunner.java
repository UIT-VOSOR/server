package vosor.server.common;

/**
 * Chạy một lần của tác vụ định kỳ: ghi log, đo metric {@code vosor.scheduled.job} (tag {@code job}, {@code outcome})
 * và không để lỗi của tác vụ lan ra scheduler.
 *
 * <p>Backend chạy một instance (AD-07) nên không có khóa phân tán. Spring không chạy chồng hai lần của cùng một
 * {@code @Scheduled}: lần sau chỉ được lên lịch khi lần trước xong.
 *
 * <p>Cách dùng trong module (tác vụ phải idempotent, vì lần chạy lỗi sẽ được làm lại ở lần kế tiếp):
 *
 * <pre>{@code
 * @Scheduled(cron = "0 * * * * *", zone = "${vosor.scheduling.zone}")
 * void removeExpiredPendingSessions() {
 *     jobs.run("marketplace.remove-expired-pending-present-sessions", presentSessions::removeExpiredPending);
 * }
 * }</pre>
 *
 * <p>Tên job dạng {@code <module>.<tác-vụ>}, duy nhất toàn hệ thống: dùng làm tag metric và trong log.
 */
public interface ScheduledJobRunner {

	/**
	 * Chạy {@code task} ngay trên luồng hiện tại.
	 *
	 * <p>Lỗi của {@code task} không lan ra ngoài: được ghi log mức ERROR và trả về {@link Outcome#FAILED}.
	 */
	Outcome run(String jobName, Runnable task);

	/** Kết quả một lần chạy. */
	enum Outcome {

		/** Tác vụ chạy xong. */
		COMPLETED,

		/** Tác vụ ném lỗi. */
		FAILED

	}

}

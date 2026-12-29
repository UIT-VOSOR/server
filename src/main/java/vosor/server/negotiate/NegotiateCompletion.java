package vosor.server.negotiate;

import java.util.Optional;

/** Chuyển Negotiate sang {@code COMPLETE} khi Post-report đủ ba phần (BR25). Gọi trong giao dịch của bên gọi. */
public interface NegotiateCompletion {

	/** Khóa Negotiate tới hết giao dịch; bắt buộc trước mọi thao tác ghi trên Post-report (ASR-13). */
	Optional<NegotiateInfo> lock(long negotiateId);

	/**
	 * Hai bên đã nộp đủ ba phần.
	 *
	 * @throws IllegalStateException nếu Negotiate không đang {@code SIGNED}
	 */
	void completeBySubmissions(long negotiateId);

}

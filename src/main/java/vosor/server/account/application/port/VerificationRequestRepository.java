package vosor.server.account.application.port;

import java.time.Instant;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import vosor.server.account.VerificationStatus;
import vosor.server.account.application.VerificationRequestDetails;

/** Yêu cầu gắn tick xanh ({@code verification_requests}). */
public interface VerificationRequestRepository {

	boolean hasPending(long accountId);

	void create(long accountId, @Nullable String message, Instant now);

	Optional<VerificationRequestDetails> findLatest(long accountId);

	Optional<VerificationRequestDetails> find(long requestId);

	Page<VerificationRequestDetails> findPending(Pageable pageable);

	/**
	 * Ghi kết quả duyệt trong một câu lệnh nguyên tử: hai Quản trị viên duyệt đồng thời thì chỉ một người thành công.
	 *
	 * @return {@code false} nếu yêu cầu không còn chờ duyệt
	 */
	boolean review(long requestId, VerificationStatus status, long adminId, @Nullable String denyReason, Instant now);

}

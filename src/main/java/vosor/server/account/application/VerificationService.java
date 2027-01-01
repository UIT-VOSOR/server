package vosor.server.account.application;

import java.time.Instant;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.VerificationReviewedEvent;
import vosor.server.account.VerificationStatus;
import vosor.server.account.application.port.AccountRepository;
import vosor.server.account.application.port.VerificationRequestRepository;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.TextInput;

/** Gửi (UC05) và duyệt (UC39) yêu cầu gắn tick xanh. Việc xác thực tổ chức diễn ra ngoài nền tảng (C-SCO-04). */
@Service
public class VerificationService {

	private final VerificationRequestRepository requests;

	private final AccountRepository accounts;

	private final ApplicationEventPublisher events;

	VerificationService(VerificationRequestRepository requests, AccountRepository accounts,
			ApplicationEventPublisher events) {
		this.requests = requests;
		this.accounts = accounts;
		this.events = events;
	}

	/** Mỗi tổ chức có tối đa một yêu cầu chờ duyệt; khóa tài khoản để hai request đồng thời không cùng tạo được. */
	@Transactional
	public VerificationRequestDetails submit(long accountId, @Nullable String message) {
		if (accounts.lockAndCheckVerified(accountId)) {
			throw new BusinessException(HttpStatus.CONFLICT, "ALREADY_VERIFIED", "Tổ chức đã được xác minh.");
		}
		if (requests.hasPending(accountId)) {
			throw new BusinessException(HttpStatus.CONFLICT, "VERIFICATION_PENDING",
					"Bạn đã có một yêu cầu xác minh đang chờ duyệt.");
		}
		requests.create(accountId, TextInput.blankToNull(message), Instant.now());
		return requests.findLatest(accountId).orElseThrow();
	}

	@Transactional(readOnly = true)
	public Optional<VerificationRequestDetails> findLatest(long accountId) {
		return requests.findLatest(accountId);
	}

	@Transactional(readOnly = true)
	public Page<VerificationRequestDetails> listPending(Pageable pageable) {
		return requests.findPending(pageable);
	}

	@Transactional(readOnly = true)
	public VerificationRequestDetails get(long requestId) {
		return requests.find(requestId)
				.orElseThrow(() -> new ResourceNotFoundException("yêu cầu xác minh", requestId));
	}

	@Transactional
	public VerificationRequestDetails accept(long requestId, long adminId) {
		return review(requestId, VerificationStatus.ACCEPTED, adminId, null);
	}

	@Transactional
	public VerificationRequestDetails deny(long requestId, long adminId, String reason) {
		return review(requestId, VerificationStatus.DENIED, adminId, reason.strip());
	}

	private VerificationRequestDetails review(long requestId, VerificationStatus status, long adminId,
			@Nullable String denyReason) {
		long accountId = get(requestId).accountId();
		Instant now = Instant.now();
		if (!requests.review(requestId, status, adminId, denyReason, now)) {
			throw new BusinessException(HttpStatus.CONFLICT, "VERIFICATION_ALREADY_REVIEWED",
					"Yêu cầu xác minh này đã được duyệt.");
		}
		if (status == VerificationStatus.ACCEPTED) {
			accounts.markVerified(accountId, now);
		}
		events.publishEvent(new VerificationReviewedEvent(requestId, accountId, status, denyReason));
		return get(requestId);
	}

}

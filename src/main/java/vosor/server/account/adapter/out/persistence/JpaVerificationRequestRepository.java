package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import vosor.server.account.VerificationStatus;
import vosor.server.account.application.VerificationRequestDetails;
import vosor.server.account.application.port.VerificationRequestRepository;

@Component
class JpaVerificationRequestRepository implements VerificationRequestRepository {

	private final VerificationRequestJpaRepository requests;

	private final AccountJpaRepository accounts;

	JpaVerificationRequestRepository(VerificationRequestJpaRepository requests, AccountJpaRepository accounts) {
		this.requests = requests;
		this.accounts = accounts;
	}

	@Override
	public boolean hasPending(long accountId) {
		return requests.existsByAccountIdAndStatus(accountId, VerificationStatus.PENDING);
	}

	@Override
	public void create(long accountId, @Nullable String message, Instant now) {
		requests.save(new VerificationRequestEntity(accounts.findById(accountId).orElseThrow(), message, now));
	}

	@Override
	public Optional<VerificationRequestDetails> findLatest(long accountId) {
		return requests.findFirstByAccountIdOrderByIdDesc(accountId).map(VerificationRequestEntity::toDetails);
	}

	@Override
	public Optional<VerificationRequestDetails> find(long requestId) {
		return requests.findById(requestId).map(VerificationRequestEntity::toDetails);
	}

	@Override
	public Page<VerificationRequestDetails> findPending(Pageable pageable) {
		return requests.findByStatus(VerificationStatus.PENDING, pageable).map(VerificationRequestEntity::toDetails);
	}

	@Override
	public boolean review(long requestId, VerificationStatus status, long adminId, @Nullable String denyReason,
			Instant now) {
		return requests.review(requestId, VerificationStatus.PENDING, status, adminId, denyReason, now) == 1;
	}

}

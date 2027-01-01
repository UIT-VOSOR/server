package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import vosor.server.account.VerificationStatus;

interface VerificationRequestJpaRepository extends Repository<VerificationRequestEntity, Long> {

	VerificationRequestEntity save(VerificationRequestEntity request);

	boolean existsByAccountIdAndStatus(long accountId, VerificationStatus status);

	@EntityGraph(attributePaths = "account")
	Optional<VerificationRequestEntity> findById(long id);

	@EntityGraph(attributePaths = "account")
	Optional<VerificationRequestEntity> findFirstByAccountIdOrderByIdDesc(long accountId);

	@EntityGraph(attributePaths = "account")
	Page<VerificationRequestEntity> findByStatus(VerificationStatus status, Pageable pageable);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
			update VerificationRequestEntity r
			set r.status = :status, r.reviewedBy = :adminId, r.reviewedAt = :now, r.denyReason = :denyReason
			where r.id = :id and r.status = :expected
			""")
	int review(long id, VerificationStatus expected, VerificationStatus status, long adminId,
			@Nullable String denyReason, Instant now);

}

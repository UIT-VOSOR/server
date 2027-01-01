package vosor.server.negotiate.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.negotiate.CancelSource;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.ProposalInfo;

/**
 * Negotiate nhìn từ một bên (UC31).
 *
 * @param packages các Package áp dụng, theo thông tin hiện hành
 * @param paymentRecipient {@code null} nếu Volunteer chưa điền
 * @param contract {@code null} nếu chưa bên nào tải hợp đồng lên
 */
public record NegotiateDetails(long id, long conversationId, Organization partner, ProposalInfo proposal,
		NegotiateStatus status, NegotiateDecision myDecision, NegotiateDecision partnerDecision,
		@Nullable LocalDate completionDeadline, @Nullable ContractDraft contract, List<PackageInfo> packages,
		List<ChecklistItem> checklist, @Nullable PaymentRecipient paymentRecipient, Instant createdAt, @Nullable Instant signedAt, @Nullable Instant cancelledAt,
		@Nullable CancelSource cancelSource, @Nullable Instant completedAt) {
}

package vosor.server.negotiate.application.port;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.UserRole;
import vosor.server.negotiate.CancelSource;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateParties;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.ChatChannel.NegotiateSummary;
import vosor.server.negotiate.application.PaymentRecipient;
import vosor.server.negotiate.domain.Negotiate;

public interface NegotiateRepository {

	Optional<NegotiateStatus> findStatus(long proposalId, long sponsorPortfolioId);

	/** @return rỗng nếu là kênh Standard */
	Optional<NegotiateSummary> findByConversation(long conversationId);

	boolean existsPendingWithProposal(long proposalId);

	/** Package được chọn áp dụng cho một Negotiate đang {@code PENDING}. */
	boolean existsPendingWithPackage(long packageId);

	/** Tạo Negotiate và cuộc hội thoại loại {@code NEGOTIATE} với hai thành viên. */
	long create(NegotiateParties parties);

	Optional<Negotiate> find(long negotiateId);

	List<Negotiate> findAll(Collection<Long> negotiateIds);

	/** Id các Negotiate {@code SIGNED} hoặc {@code COMPLETE} của một bên. */
	Set<Long> findSignedIds(UserRole role, long portfolioId);

	/** Đang {@code SIGNED}, có ít nhất một mục checklist và mọi mục đã nhận. */
	List<Long> findSignedIdsWithCompletedChecklist();

	/** Khóa Negotiate tới hết giao dịch; bắt buộc trước mọi thao tác ghi (ASR-13). */
	Optional<Negotiate> lock(long negotiateId);

	/**
	 * Mới mở trước.
	 *
	 * @param role {@code VOLUNTEER} hoặc {@code SPONSOR}, cho biết {@code portfolioId} thuộc bảng nào
	 * @param status {@code null} là mọi trạng thái
	 */
	CursorPage<Negotiate> findByParty(UserRole role, long portfolioId, @Nullable NegotiateStatus status,
			CursorPageRequest page);

	/** Gọi sau {@link #lock}. */
	void updateDecisions(long negotiateId, NegotiateDecision volunteer, NegotiateDecision sponsor);

	/** Gọi sau {@link #lock}. */
	void markCancelled(long negotiateId, CancelSource source);

	/** Gọi sau {@link #lock}. */
	void markSigned(long negotiateId);

	/** Post-report đủ ba phần (BR25). Gọi sau {@link #lock}. */
	void markCompletedBySubmissions(long negotiateId);

	/** Gọi sau {@link #lock}. */
	void updateCompletionDeadline(long negotiateId, LocalDate deadline);

	/**
	 * Proposal có ít nhất một Negotiate đã ký ({@code SIGNED} hoặc {@code COMPLETE}) và không còn Negotiate nào
	 * {@code PENDING} (BR22, quyết định D-22).
	 */
	boolean isProposalSettled(long proposalId);

	/** Id các Package áp dụng theo id Negotiate; Negotiate chưa chọn Package thì không có trong kết quả. */
	Map<Long, List<Long>> findPackageIds(Collection<Long> negotiateIds);

	/** Thêm Package mới chọn, xóa Package bị bỏ chọn; Package đã chọn từ trước giữ bên chọn cũ. Gọi sau {@link #lock}. */
	void replacePackages(long negotiateId, Set<Long> packageIds, long selectedByAccountId);

	/** Theo id Negotiate; Negotiate chưa có thông tin nhận tiền thì không có trong kết quả. */
	Map<Long, PaymentRecipient> findPaymentRecipients(Collection<Long> negotiateIds);

	/** Gọi sau {@link #lock}. */
	void updatePaymentRecipient(long negotiateId, PaymentRecipient recipient);

}

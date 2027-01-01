package vosor.server.negotiate.adapter.in.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.CancelSource;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.adapter.in.web.ChatPartnerResponse.PartnerInfo;
import vosor.server.negotiate.application.ChecklistItem;
import vosor.server.negotiate.application.ContractDraft;
import vosor.server.negotiate.application.NegotiateDetails;
import vosor.server.negotiate.application.PaymentRecipient;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageType;

record NegotiateResponse(
		long id,
		@Schema(description = "Hội thoại của Negotiate, dùng với API chat") long conversationId,
		PartnerInfo partner,
		ProposalSummary proposal,
		NegotiateStatus status,
		@Schema(description = "Lựa chọn của tổ chức đang đăng nhập") NegotiateDecision myDecision,
		@Schema(description = "Lựa chọn của đối tác") NegotiateDecision partnerDecision,
		@Schema(description = "Hạn hoàn tất, cũng là hạn Post-report; null nếu Sponsor chưa đặt")
		@Nullable LocalDate completionDeadline,
		@Schema(description = "Hợp đồng bản mềm mới nhất; null nếu chưa có") @Nullable ContractInfo contract,
		@Schema(description = "Các Package áp dụng, theo thông tin hiện hành") List<PackageSummary> packages,
		List<ChecklistItemInfo> checklist,
		@Schema(description = "Người đại diện nhận tiền; null nếu Volunteer chưa điền")
		@Nullable PaymentRecipient paymentRecipient,
		Instant createdAt,
		@Nullable Instant signedAt,
		@Nullable Instant cancelledAt,
		@Nullable CancelSource cancelSource,
		@Nullable Instant completedAt) {

	static NegotiateResponse of(NegotiateDetails details) {
		ContractDraft contract = details.contract();
		return new NegotiateResponse(details.id(), details.conversationId(), PartnerInfo.of(details.partner()),
				new ProposalSummary(details.proposal().id(), details.proposal().name(), details.proposal().status()),
				details.status(), details.myDecision(), details.partnerDecision(), details.completionDeadline(),
				contract != null ? new ContractInfo(contract.fileName(), contract.uploadedByAccountId(),
						contract.uploadedAt()) : null,
				details.packages().stream().map(PackageSummary::of).toList(),
				details.checklist().stream().map(ChecklistItemInfo::of).toList(), details.paymentRecipient(),
				details.createdAt(), details.signedAt(), details.cancelledAt(), details.cancelSource(), details.completedAt());
	}

	record ProposalSummary(long id, String name, OpenStatus status) {
	}

	record ContractInfo(String fileName, long uploadedByAccountId, Instant uploadedAt) {
	}

	record PackageSummary(long id, String name, PackageType type,
			@Schema(description = "VNĐ, chỉ có với Package hiện kim") @Nullable BigDecimal cashAmount) {

		static PackageSummary of(PackageInfo info) {
			return new PackageSummary(info.id(), info.name(), info.type(), info.cashAmount());
		}

	}

	record ChecklistItemInfo(long id, ChecklistItem.Type type, String description,
			@Schema(description = "VNĐ, chỉ có với khoản hiện kim") @Nullable BigDecimal amount,
			@Nullable Integer quantity, @Nullable String unit, boolean received, @Nullable Instant receivedAt,
			@Schema(description = "Trạng thái đơn thanh toán mới nhất; null nếu chưa có đơn hoặc là hiện vật")
			ChecklistItem.@Nullable PaymentStatus paymentStatus,
			@Nullable Instant paidAt) {

		static ChecklistItemInfo of(ChecklistItem item) {
			ChecklistItem.Payment payment = item.payment();
			return new ChecklistItemInfo(item.id(), item.type(), item.description(), item.amount(), item.quantity(),
					item.unit(), item.received(), item.receivedAt(), payment != null ? payment.status() : null,
					payment != null ? payment.paidAt() : null);
		}

	}

}

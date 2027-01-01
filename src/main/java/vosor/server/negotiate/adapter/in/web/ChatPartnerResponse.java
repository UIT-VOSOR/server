package vosor.server.negotiate.adapter.in.web;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.common.AccountStatus;
import vosor.server.common.UserRole;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.ChatChannel;
import vosor.server.negotiate.application.ChatPartner;

record ChatPartnerResponse(
		PartnerInfo partner,
		@Schema(description = "Kênh Standard; null nếu hai bên chưa mở kênh") @Nullable StandardChannelResponse standard,
		@Schema(description = "Các Negotiate với đối tác, mới nhất trước") List<NegotiateChannelResponse> negotiates) {

	static ChatPartnerResponse of(ChatPartner partner) {
		ChatChannel standard = partner.standard();
		return new ChatPartnerResponse(PartnerInfo.of(partner.organization()),
				standard != null ? new StandardChannelResponse(standard.conversationId(), standard.lastMessageAt(),
						standard.unreadCount()) : null,
				partner.negotiates().stream().map(NegotiateChannelResponse::of).toList());
	}

	record PartnerInfo(
			long accountId,
			@Schema(description = "VOLUNTEER hoặc SPONSOR") UserRole organizationType,
			String name,
			@Schema(description = "URL tạm thời của logo, hạn 5 phút; không lưu lại") @Nullable URI logoUrl,
			@Schema(description = "Có tick xanh Verified") boolean verified,
			@Schema(description = "BLOCKED thì không gửi tin được") AccountStatus status) {

		static PartnerInfo of(Organization organization) {
			return new PartnerInfo(organization.accountId(), organization.role(), organization.name(),
					organization.logoUrl(), organization.verified(), organization.status());
		}

		/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
		@Override
		public String toString() {
			return "PartnerInfo[accountId=%d]".formatted(accountId);
		}

	}

	record StandardChannelResponse(long conversationId, @Nullable Instant lastMessageAt,
			@Schema(description = "Số tin của đối tác chưa đọc") long unreadCount) {
	}

	record NegotiateChannelResponse(long negotiateId, long conversationId, long proposalId, String proposalName,
			@Schema(description = "Chỉ gửi tin được khi PENDING hoặc SIGNED") NegotiateStatus status,
			@Nullable Instant lastMessageAt, @Schema(description = "Số tin của đối tác chưa đọc") long unreadCount) {

		static NegotiateChannelResponse of(ChatPartner.NegotiateChannel negotiate) {
			ChatChannel channel = negotiate.channel();
			return new NegotiateChannelResponse(negotiate.negotiate().id(), channel.conversationId(),
					negotiate.negotiate().proposalId(), negotiate.proposalName(), negotiate.negotiate().status(),
					channel.lastMessageAt(), channel.unreadCount());
		}

	}

}

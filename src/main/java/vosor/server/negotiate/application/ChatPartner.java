package vosor.server.negotiate.application;

import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;

/**
 * Chat gom theo đối tác (BR24): kênh Standard và các Negotiate với tổ chức đó.
 *
 * @param standard {@code null} nếu hai bên chưa mở kênh Standard
 * @param negotiates mới nhất trước
 */
public record ChatPartner(Organization organization, @Nullable ChatChannel standard,
		List<NegotiateChannel> negotiates) {

	public record NegotiateChannel(ChatChannel channel, ChatChannel.NegotiateSummary negotiate, String proposalName) {
	}

}

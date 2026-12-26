package vosor.server.negotiate.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.BusinessException;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.negotiate.ConversationUnreadEvent;
import vosor.server.negotiate.MessageSentEvent;
import vosor.server.negotiate.application.ChatChannel.NegotiateSummary;
import vosor.server.negotiate.application.ChatPartner.NegotiateChannel;
import vosor.server.negotiate.application.port.ConversationRepository;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;

/** Chat Standard và chat trong Negotiate, gom theo đối tác (UC23, BR24). */
@Service
@Transactional
public class ChatService {

	private final ConversationRepository conversations;

	private final NegotiateRepository negotiates;

	private final OrganizationDirectory organizations;

	private final ProposalPackageCatalog catalog;

	private final ApplicationEventPublisher events;

	ChatService(ConversationRepository conversations, NegotiateRepository negotiates,
			OrganizationDirectory organizations, ProposalPackageCatalog catalog, ApplicationEventPublisher events) {
		this.conversations = conversations;
		this.negotiates = negotiates;
		this.organizations = organizations;
		this.catalog = catalog;
		this.events = events;
	}

	@Transactional(readOnly = true)
	public CursorPage<ChatPartner> listPartners(long accountId, CursorPageRequest page) {
		CursorPage<PartnerActivity> activities = conversations.findPartners(accountId, page);
		Map<Long, ChatPartner> partners = partners(accountId,
				activities.content().stream().map(PartnerActivity::partnerAccountId).toList());
		return activities.map(activity -> partners.get(activity.partnerAccountId()));
	}

	/** UC23-BR2: mở kênh Standard với một tổ chức; đã có thì dùng lại. */
	public ChatPartner open(long accountId, long partnerAccountId) {
		if (accountId == partnerAccountId) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "CANNOT_CHAT_SELF",
					"Không thể nhắn tin cho chính tổ chức của bạn");
		}
		if (organizations.findPublic(partnerAccountId).isEmpty()) {
			throw new ResourceNotFoundException("tổ chức", partnerAccountId);
		}
		conversations.openStandard(accountId, partnerAccountId);
		return partners(accountId, List.of(partnerAccountId)).get(partnerAccountId);
	}

	@Transactional(readOnly = true)
	public CursorPage<MessageData> listMessages(long accountId, long conversationId, CursorPageRequest page) {
		if (!conversations.isParticipant(conversationId, accountId)) {
			throw notFound(conversationId);
		}
		return conversations.findMessages(conversationId, page);
	}

	/** UC23-BR4. Gửi được khi đối tác không bị chặn và Negotiate, nếu có, chưa kết thúc (quyết định D-21). */
	public MessageData send(long accountId, long conversationId, String content) {
		long partnerId = lock(accountId, conversationId);
		if (organizations.findByAccountIds(Set.of(partnerId)).get(partnerId).isBlocked()) {
			throw new BusinessException(HttpStatus.CONFLICT, "PARTNER_BLOCKED",
					"Tổ chức này đang bị chặn nên không nhận tin nhắn.");
		}
		Optional<NegotiateSummary> negotiate = negotiates.findByConversation(conversationId);
		if (negotiate.isPresent() && !negotiate.get().status().acceptsMessages()) {
			throw new BusinessException(HttpStatus.CONFLICT, "NEGOTIATE_CLOSED",
					"Negotiate đã kết thúc nên hội thoại chỉ còn đọc được.");
		}
		boolean partnerHadUnread = conversations.hasUnread(conversationId, partnerId);
		MessageData message = conversations.addMessage(conversationId, accountId, content.strip());
		events.publishEvent(new MessageSentEvent(message.id(), conversationId));
		if (!partnerHadUnread) {
			events.publishEvent(new ConversationUnreadEvent(message.id(), conversationId,
					negotiate.map(NegotiateSummary::id).orElse(null), accountId, partnerId));
		}
		return message;
	}

	/** UC23-BR3. */
	public void markRead(long accountId, long conversationId) {
		lock(accountId, conversationId);
		conversations.markRead(conversationId, accountId);
	}

	@Transactional(readOnly = true)
	public Optional<MessageData> findMessage(long messageId) {
		return conversations.findMessage(messageId);
	}

	private long lock(long accountId, long conversationId) {
		return conversations.lock(conversationId, accountId).orElseThrow(() -> notFound(conversationId));
	}

	private Map<Long, ChatPartner> partners(long accountId, Collection<Long> partnerIds) {
		Map<Long, Organization> organizationsById = organizations.findByAccountIds(partnerIds);
		Map<Long, List<ChatChannel>> channels = conversations.findChannels(accountId, partnerIds).stream()
				.collect(Collectors.groupingBy(ChatChannel::partnerAccountId));
		Map<Long, ProposalInfo> proposals = catalog.findProposals(channels.values().stream().flatMap(List::stream)
				.map(ChatChannel::negotiate).filter(negotiate -> negotiate != null)
				.map(NegotiateSummary::proposalId).collect(Collectors.toSet()));
		return partnerIds.stream().collect(Collectors.toMap(id -> id,
				id -> partner(organizationsById.get(id), channels.getOrDefault(id, List.of()), proposals)));
	}

	private static ChatPartner partner(Organization organization, List<ChatChannel> channels,
			Map<Long, ProposalInfo> proposals) {
		ChatChannel standard = channels.stream().filter(channel -> channel.negotiate() == null).findFirst()
				.orElse(null);
		List<NegotiateChannel> negotiates = channels.stream().filter(channel -> channel.negotiate() != null)
				.map(channel -> new NegotiateChannel(channel, channel.negotiate(),
						proposals.get(channel.negotiate().proposalId()).name()))
				.toList();
		return new ChatPartner(organization, standard, negotiates);
	}

	private static ResourceNotFoundException notFound(long conversationId) {
		return new ResourceNotFoundException("hội thoại", conversationId);
	}

}

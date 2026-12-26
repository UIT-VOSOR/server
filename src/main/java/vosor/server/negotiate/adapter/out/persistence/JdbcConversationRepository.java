package vosor.server.negotiate.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.ChatChannel;
import vosor.server.negotiate.application.ChatChannel.NegotiateSummary;
import vosor.server.negotiate.application.MessageData;
import vosor.server.negotiate.application.PartnerActivity;
import vosor.server.negotiate.application.port.ConversationRepository;

@Component
class JdbcConversationRepository implements ConversationRepository {

	private static final String SELECT_MESSAGES = "select id, conversation_id, sender_account_id, content, sent_at from messages ";

	private final JdbcClient jdbc;

	JdbcConversationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean isParticipant(long conversationId, long accountId) {
		return jdbc.sql("""
				select exists (select 1 from conversation_participants where conversation_id = ? and account_id = ?)
				""").params(conversationId, accountId).query(Boolean.class).single();
	}

	/** ERD không có ràng buộc UNIQUE cho cặp tổ chức, nên khóa theo cặp rồi kiểm tra lại trước khi tạo. */
	@Override
	public void openStandard(long accountId, long partnerAccountId) {
		if (existsStandard(accountId, partnerAccountId)) {
			return;
		}
		jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
				.param("standard-chat:%d:%d".formatted(Math.min(accountId, partnerAccountId),
						Math.max(accountId, partnerAccountId)))
				.query((rs, rowNum) -> true).single();
		if (existsStandard(accountId, partnerAccountId)) {
			return;
		}
		long conversationId = jdbc.sql("insert into conversations (type) values ('STANDARD') returning id")
				.query(Long.class).single();
		jdbc.sql("insert into conversation_participants (conversation_id, account_id) values (?, ?), (?, ?)")
				.params(conversationId, accountId, conversationId, partnerAccountId).update();
	}

	private boolean existsStandard(long accountId, long partnerAccountId) {
		return jdbc.sql("""
				select exists (
				    select 1 from conversation_participants me
				    join conversation_participants partner on partner.conversation_id = me.conversation_id
				    join conversations c on c.id = me.conversation_id
				    where me.account_id = ? and partner.account_id = ? and c.type = 'STANDARD')
				""").params(accountId, partnerAccountId).query(Boolean.class).single();
	}

	@Override
	public CursorPage<PartnerActivity> findPartners(long accountId, CursorPageRequest page) {
		Cursor after = page.after();
		StatementSpec query = jdbc.sql("""
				select partner_id, last_activity_at from (
				    select partner.account_id as partner_id,
				           max(coalesce(c.last_message_at, c.created_at)) as last_activity_at
				    from conversation_participants me
				    join conversations c on c.id = me.conversation_id
				    join conversation_participants partner
				        on partner.conversation_id = c.id and partner.account_id <> me.account_id
				    where me.account_id = :accountId and (c.type = 'NEGOTIATE' or c.last_message_at is not null)
				    group by partner.account_id
				) partners
				""" + (after != null ? " where (last_activity_at, partner_id) < (:afterActivityAt, :afterId)" : "")
				+ " order by last_activity_at desc, partner_id desc limit :fetchSize")
				.param("accountId", accountId).param("fetchSize", page.fetchSize());
		if (after != null) {
			query = query.param("afterActivityAt", after.createdAt().atOffset(ZoneOffset.UTC))
					.param("afterId", after.id());
		}
		List<PartnerActivity> rows = query.query((rs, rowNum) -> new PartnerActivity(rs.getLong("partner_id"),
				rs.getObject("last_activity_at", OffsetDateTime.class).toInstant())).list();
		return CursorPage.of(rows, page, row -> new Cursor(row.lastActivityAt(), row.partnerAccountId()));
	}

	@Override
	public List<ChatChannel> findChannels(long accountId, Collection<Long> partnerAccountIds) {
		if (partnerAccountIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				select c.id, partner.account_id as partner_id, c.last_message_at,
				       n.id as negotiate_id, n.proposal_id, n.status,
				       (select count(*) from messages m
				        where m.conversation_id = c.id and m.sender_account_id <> me.account_id
				          and m.sent_at > coalesce(me.last_read_at, '-infinity')) as unread_count
				from conversation_participants me
				join conversations c on c.id = me.conversation_id
				join conversation_participants partner
				    on partner.conversation_id = c.id and partner.account_id <> me.account_id
				left join negotiates n on n.conversation_id = c.id
				where me.account_id = :accountId and partner.account_id in (:partnerIds)
				order by c.created_at desc, c.id desc
				""").param("accountId", accountId).param("partnerIds", partnerAccountIds)
				.query(JdbcConversationRepository::mapChannel).list();
	}

	@Override
	public Optional<Long> lock(long conversationId, long accountId) {
		return jdbc.sql("""
				select partner.account_id from conversations c
				join conversation_participants me on me.conversation_id = c.id and me.account_id = ?
				join conversation_participants partner on partner.conversation_id = c.id and partner.account_id <> ?
				where c.id = ? for update of c
				""").params(accountId, accountId, conversationId).query(Long.class).optional();
	}

	@Override
	public boolean hasUnread(long conversationId, long accountId) {
		return jdbc.sql("""
				select exists (
				    select 1 from conversation_participants me
				    join messages m on m.conversation_id = me.conversation_id and m.sender_account_id <> me.account_id
				    where me.conversation_id = ? and me.account_id = ?
				      and m.sent_at > coalesce(me.last_read_at, '-infinity'))
				""").params(conversationId, accountId).query(Boolean.class).single();
	}

	/** Không dùng {@code now()}: đó là lúc giao dịch bắt đầu, có thể sớm hơn tin đã lưu trong lúc chờ khóa. */
	@Override
	public MessageData addMessage(long conversationId, long senderAccountId, String content) {
		return jdbc.sql("""
				with touched as (
				    update conversations
				    set last_message_at = greatest(clock_timestamp(), last_message_at + interval '1 microsecond')
				    where id = :conversationId returning last_message_at
				)
				insert into messages (conversation_id, sender_account_id, content, sent_at)
				select :conversationId, :senderId, :content, last_message_at from touched
				returning id, conversation_id, sender_account_id, content, sent_at
				""").param("conversationId", conversationId).param("senderId", senderAccountId)
				.param("content", content).query(JdbcConversationRepository::mapMessage).single();
	}

	@Override
	public void markRead(long conversationId, long accountId) {
		jdbc.sql("""
				update conversation_participants me set last_read_at = c.last_message_at from conversations c
				where c.id = me.conversation_id and me.conversation_id = ? and me.account_id = ?
				""").params(conversationId, accountId).update();
	}

	@Override
	public Optional<MessageData> findMessage(long messageId) {
		return jdbc.sql(SELECT_MESSAGES + "where id = ?").param(messageId)
				.query(JdbcConversationRepository::mapMessage).optional();
	}

	@Override
	public CursorPage<MessageData> findMessages(long conversationId, CursorPageRequest page) {
		Cursor after = page.after();
		StatementSpec query = jdbc.sql(SELECT_MESSAGES + "where conversation_id = :conversationId"
				+ (after != null ? " and (sent_at, id) < (:afterSentAt, :afterId)" : "")
				+ " order by sent_at desc, id desc limit :fetchSize")
				.param("conversationId", conversationId).param("fetchSize", page.fetchSize());
		if (after != null) {
			query = query.param("afterSentAt", after.createdAt().atOffset(ZoneOffset.UTC))
					.param("afterId", after.id());
		}
		List<MessageData> rows = query.query(JdbcConversationRepository::mapMessage).list();
		return CursorPage.of(rows, page, row -> new Cursor(row.sentAt(), row.id()));
	}

	private static MessageData mapMessage(ResultSet rs, int rowNum) throws SQLException {
		return new MessageData(rs.getLong("id"), rs.getLong("conversation_id"), rs.getLong("sender_account_id"),
				rs.getString("content"), rs.getObject("sent_at", OffsetDateTime.class).toInstant());
	}

	private static ChatChannel mapChannel(ResultSet rs, int rowNum) throws SQLException {
		String status = rs.getString("status");
		NegotiateSummary negotiate = status != null ? new NegotiateSummary(rs.getLong("negotiate_id"),
				rs.getLong("proposal_id"), NegotiateStatus.valueOf(status)) : null;
		return new ChatChannel(rs.getLong("id"), rs.getLong("partner_id"),
				toInstant(rs.getObject("last_message_at", OffsetDateTime.class)), rs.getLong("unread_count"),
				negotiate);
	}

	private static @Nullable Instant toInstant(@Nullable OffsetDateTime time) {
		return time != null ? time.toInstant() : null;
	}

}

package vosor.server.administration.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.administration.application.NewNotification;
import vosor.server.administration.application.NotificationData;
import vosor.server.administration.application.NotificationRef;
import vosor.server.administration.application.NotificationType;
import vosor.server.administration.application.port.NotificationRepository;
import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;

@Component
class JdbcNotificationRepository implements NotificationRepository {

	private final JdbcClient jdbc;

	JdbcNotificationRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<Long> createIfAbsent(NewNotification notification) {
		return jdbc.sql("""
				insert into notifications (account_id, event_key, type, title, content, ref_type, ref_id)
				values (:accountId, :eventKey, cast(:type as notification_type), :title, cast(:content as text),
				        :refType, :refId)
				on conflict (account_id, event_key) do nothing
				returning id
				""")
				.param("accountId", notification.accountId()).param("eventKey", notification.eventKey())
				.param("type", notification.type().name()).param("title", notification.title())
				.param("content", notification.content())
				.param("refType", notification.ref().type().name().toLowerCase(Locale.ROOT))
				.param("refId", notification.ref().id()).query(Long.class).optional();
	}

	@Override
	public Optional<NotificationData> find(long notificationId) {
		return jdbc.sql("""
				select id, type, title, content, ref_type, ref_id, is_read, created_at from notifications where id = ?
				""").param(notificationId).query(JdbcNotificationRepository::map).optional();
	}

	@Override
	public CursorPage<NotificationData> findByAccount(long accountId, CursorPageRequest page) {
		Cursor after = page.after();
		StatementSpec query = jdbc.sql("""
				select id, type, title, content, ref_type, ref_id, is_read, created_at from notifications
				where account_id = :accountId
				""" + (after != null ? " and (created_at, id) < (:afterCreatedAt, :afterId)" : "")
				+ " order by created_at desc, id desc limit :fetchSize")
				.param("accountId", accountId).param("fetchSize", page.fetchSize());
		if (after != null) {
			query = query.param("afterCreatedAt", after.createdAt().atOffset(ZoneOffset.UTC))
					.param("afterId", after.id());
		}
		List<NotificationData> rows = query.query(JdbcNotificationRepository::map).list();
		return CursorPage.of(rows, page, row -> new Cursor(row.createdAt(), row.id()));
	}

	@Override
	public long countUnread(long accountId) {
		return jdbc.sql("select count(*) from notifications where account_id = ? and not is_read").param(accountId)
				.query(Long.class).single();
	}

	@Override
	public boolean markRead(long accountId, long notificationId) {
		return jdbc.sql("update notifications set is_read = true where id = ? and account_id = ?")
				.params(notificationId, accountId).update() == 1;
	}

	private static NotificationData map(ResultSet rs, int rowNum) throws SQLException {
		String refType = rs.getString("ref_type");
		return new NotificationData(rs.getLong("id"), NotificationType.valueOf(rs.getString("type")),
				rs.getString("title"), rs.getString("content"),
				refType != null ? new NotificationRef(
						NotificationRef.Type.valueOf(refType.toUpperCase(Locale.ROOT)), rs.getLong("ref_id")) : null,
				rs.getBoolean("is_read"), rs.getObject("created_at", OffsetDateTime.class).toInstant());
	}

}

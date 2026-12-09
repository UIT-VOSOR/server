package vosor.server.common.events;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import vosor.server.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Job dọn {@code event_publication}: chỉ xóa bản ghi đã hoàn tất quá thời gian lưu giữ (mặc định 30 ngày).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CompletedEventPublicationCleanupJobTests {

	@Autowired
	CompletedEventPublicationCleanupJob job;

	@Autowired
	JdbcClient jdbc;

	@AfterEach
	void removeTestPublications() {
		// Bản ghi giả (event_type không có thật) không được sót lại cho registry đọc khi tắt ứng dụng
		jdbc.sql("delete from event_publication where listener_id = 'test.listener'").update();
	}

	@Test
	void deletesOnlyCompletedPublicationsOlderThanRetention() {
		UUID oldCompleted = insertPublication("now() - interval '40 days'", "now() - interval '40 days'");
		UUID recentCompleted = insertPublication("now() - interval '1 day'", "now() - interval '1 day'");
		UUID oldIncomplete = insertPublication("now() - interval '40 days'", null);

		job.cleanUp();

		assertThat(storedIds(oldCompleted, recentCompleted, oldIncomplete))
				.containsExactlyInAnyOrder(recentCompleted, oldIncomplete);
	}

	private UUID insertPublication(String publicationDate, String completionDate) {
		UUID id = UUID.randomUUID();
		jdbc.sql("""
				insert into event_publication (id, listener_id, event_type, serialized_event, publication_date,
				    completion_date, status)
				values (?, 'test.listener', 'test.Event', '{}', %s, %s, %s)
				""".formatted(publicationDate, completionDate == null ? "null" : completionDate,
				completionDate == null ? "'PUBLISHED'" : "'COMPLETED'"))
				.param(id).update();
		return id;
	}

	private List<UUID> storedIds(UUID... ids) {
		return jdbc.sql("select id from event_publication where id in (?, ?, ?)")
				.params((Object[]) ids).query(UUID.class).list();
	}

}

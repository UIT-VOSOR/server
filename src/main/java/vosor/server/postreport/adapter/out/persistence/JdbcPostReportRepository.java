package vosor.server.postreport.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.postreport.application.Evidence;
import vosor.server.postreport.application.FormContent;
import vosor.server.postreport.application.NewEvidence;
import vosor.server.postreport.application.PostReport;
import vosor.server.postreport.application.QuestionType;
import vosor.server.postreport.application.RemovedPart;
import vosor.server.postreport.application.Review;
import vosor.server.postreport.application.ReviewForm;
import vosor.server.postreport.application.port.PostReportRepository;

@Component
class JdbcPostReportRepository implements PostReportRepository {

	private static final String SELECT = """
			select p.id, p.negotiate_id, p.opened_at, p.evidence_submitted_at
			from post_reports p\s""";

	private final JdbcClient jdbc;

	JdbcPostReportRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public OptionalLong createIfAbsent(long negotiateId) {
		return jdbc.sql("""
				insert into post_reports (negotiate_id) values (?) on conflict (negotiate_id) do nothing returning id
				""").param(negotiateId).query(Long.class).optional().map(OptionalLong::of).orElse(OptionalLong.empty());
	}

	@Override
	public Optional<PostReport> findByNegotiate(long negotiateId) {
		return load(jdbc.sql(SELECT + "where p.negotiate_id = ?").param(negotiateId).query(ReportRow::map).list())
				.stream().findFirst();
	}

	@Override
	public Set<Long> findOpenedNegotiateIds(Collection<Long> negotiateIds) {
		if (negotiateIds.isEmpty()) {
			return Set.of();
		}
		return jdbc.sql("select negotiate_id from post_reports where negotiate_id in (:ids)")
				.param("ids", negotiateIds).query(Long.class).set();
	}

	@Override
	public CursorPage<PostReport> findWithContent(Collection<Long> negotiateIds, CursorPageRequest page) {
		if (negotiateIds.isEmpty()) {
			return new CursorPage<>(List.of(), null);
		}
		Cursor after = page.after();
		StatementSpec query = jdbc.sql(SELECT + """
				where p.negotiate_id in (:ids)
				  and (exists (select 1 from post_report_evidences e
				               where e.post_report_id = p.id and e.deleted_at is null)
				       or exists (select 1 from review_submissions s
				                  join review_answers a on a.review_submission_id = s.id
				                  where s.post_report_id = p.id and a.deleted_at is null))
				""" + (after != null ? " and (p.opened_at, p.id) < (:afterOpenedAt, :afterId)" : "")
				+ " order by p.opened_at desc, p.id desc limit :fetchSize")
				.param("ids", negotiateIds).param("fetchSize", page.fetchSize());
		if (after != null) {
			query = query.param("afterOpenedAt", after.createdAt().atOffset(ZoneOffset.UTC))
					.param("afterId", after.id());
		}
		CursorPage<ReportRow> rows = CursorPage.of(query.query(ReportRow::map).list(), page,
				row -> new Cursor(row.openedAt(), row.id()));
		return new CursorPage<>(load(rows.content()), rows.nextCursor());
	}

	@Override
	public long createForm(long postReportId, long creatorAccountId, FormContent content) {
		long formId = jdbc.sql("""
				insert into review_forms (post_report_id, creator_account_id, title) values (?, ?, ?) returning id
				""").params(postReportId, creatorAccountId, content.title()).query(Long.class).single();
		insertQuestions(formId, content.questions());
		return formId;
	}

	@Override
	public void replaceForm(long formId, FormContent content) {
		jdbc.sql("update review_forms set title = ?, updated_at = now() where id = ?")
				.params(content.title(), formId).update();
		jdbc.sql("delete from review_questions where review_form_id = ?").param(formId).update();
		insertQuestions(formId, content.questions());
	}

	@Override
	public void publishForm(long formId) {
		jdbc.sql("update review_forms set published_at = now() where id = ?").param(formId).update();
	}

	private void insertQuestions(long formId, List<FormContent.Question> questions) {
		for (int index = 0; index < questions.size(); index++) {
			FormContent.Question question = questions.get(index);
			jdbc.sql("""
					insert into review_questions (review_form_id, type, content, sort_order)
					values (?, cast(? as question_type), ?, ?)
					""").params(formId, question.type().name(), question.content(), index).update();
		}
	}

	@Override
	public long createReview(long postReportId, long formId, long reviewerAccountId) {
		return jdbc.sql("""
				insert into review_submissions (post_report_id, review_form_id, reviewer_account_id) values (?, ?, ?)
				returning id
				""").params(postReportId, formId, reviewerAccountId).query(Long.class).single();
	}

	@Override
	public void addAnswers(long reviewId, List<Review.Answer> answers) {
		for (Review.Answer answer : answers) {
			jdbc.sql("""
					insert into review_answers (review_submission_id, review_question_id, star_value, text_value)
					values (:reviewId, :questionId, cast(:star as smallint), cast(:text as text))
					""").param("reviewId", reviewId).param("questionId", answer.questionId())
					.param("star", answer.star()).param("text", answer.text()).update();
		}
	}

	@Override
	public void addEvidences(long postReportId, List<NewEvidence> evidences) {
		for (NewEvidence evidence : evidences) {
			jdbc.sql("""
					insert into post_report_evidences (post_report_id, image_url, caption)
					values (:postReportId, :key, cast(:caption as text))
					""").param("postReportId", postReportId).param("key", evidence.key())
					.param("caption", evidence.caption()).update();
		}
		jdbc.sql("""
				update post_reports set evidence_submitted_at = now() where id = ?
				""").param(postReportId).update();
	}

	@Override
	public Optional<RemovedPart> removeTextAnswer(long answerId, long adminId) {
		return remove("review_answers", answerId, adminId, """
				select p.id, p.negotiate_id, s.reviewer_account_id
				from review_answers a join review_submissions s on s.id = a.review_submission_id
				join post_reports p on p.id = s.post_report_id
				where a.id = ? and a.text_value is not null for no key update of p
				""");
	}

	@Override
	public Optional<RemovedPart> removeEvidence(long evidenceId, long adminId) {
		return remove("post_report_evidences", evidenceId, adminId, """
				select p.id, p.negotiate_id, null::bigint as reviewer_account_id
				from post_report_evidences e join post_reports p on p.id = e.post_report_id
				where e.id = ? for no key update of p
				""");
	}

	/**
	 * Khóa Post-report trước, để hai Quản trị viên xóa cùng lúc vẫn đếm đúng số nội dung đã xóa. Dùng
	 * {@code no key update} vì khóa mạnh hơn sẽ chặn kiểm tra khóa ngoại của lần nộp đang chạy và có thể deadlock.
	 */
	private Optional<RemovedPart> remove(String table, long id, long adminId, String lockQuery) {
		Optional<RemovedPart> part = jdbc.sql(lockQuery).param(id)
				.query((rs, rowNum) -> new RemovedPart(rs.getLong("id"), rs.getLong("negotiate_id"),
						rs.getObject("reviewer_account_id", Long.class)))
				.optional();
		return part.filter(found -> jdbc.sql("update " + table
				+ " set deleted_at = now(), deleted_by = ? where id = ? and deleted_at is null")
				.params(adminId, id).update() == 1);
	}

	@Override
	public int countRemoved(long postReportId, long reviewerAccountId, boolean includeEvidences) {
		return jdbc.sql("""
				select (select count(*) from review_answers a
				        join review_submissions s on s.id = a.review_submission_id
				        where s.post_report_id = :id and s.reviewer_account_id = :reviewer
				          and a.deleted_at is not null)
				     + (select count(*) from post_report_evidences e
				        where :includeEvidences and e.post_report_id = :id and e.deleted_at is not null)
				""").param("id", postReportId).param("reviewer", reviewerAccountId)
				.param("includeEvidences", includeEvidences).query(Integer.class).single();
	}

	/** Đọc nội dung của mọi Post-report trong danh sách bằng số truy vấn cố định, giữ nguyên thứ tự. */
	private List<PostReport> load(List<ReportRow> rows) {
		if (rows.isEmpty()) {
			return List.of();
		}
		List<Long> ids = rows.stream().map(ReportRow::id).toList();
		Map<Long, List<ReviewForm>> forms = byReport(findForms(ids), ReviewForm::postReportId);
		Map<Long, List<Review>> reviews = byReport(findReviews(ids), Review::postReportId);
		Map<Long, List<Evidence>> evidences = byReport(jdbc.sql("""
				select id, post_report_id, image_url, caption from post_report_evidences
				where post_report_id in (:ids) and deleted_at is null order by id
				""").param("ids", ids)
				.query((rs, rowNum) -> new Evidence(rs.getLong("id"), rs.getLong("post_report_id"),
						rs.getString("image_url"), rs.getString("caption")))
				.list(), Evidence::postReportId);
		return rows.stream().map(row -> new PostReport(row.id(), row.negotiateId(), row.openedAt(),
				row.evidenceSubmittedAt(), forms.getOrDefault(row.id(), List.of()),
				reviews.getOrDefault(row.id(), List.of()), evidences.getOrDefault(row.id(), List.of()))).toList();
	}

	private List<ReviewForm> findForms(List<Long> postReportIds) {
		record QuestionRow(long formId, ReviewForm.Question question) {
		}
		Map<Long, List<ReviewForm.Question>> questions = jdbc.sql("""
				select q.id, q.review_form_id, q.type, q.content
				from review_questions q join review_forms f on f.id = q.review_form_id
				where f.post_report_id in (:ids) order by q.sort_order, q.id
				""").param("ids", postReportIds)
				.query((rs, rowNum) -> new QuestionRow(rs.getLong("review_form_id"), new ReviewForm.Question(
						rs.getLong("id"), QuestionType.valueOf(rs.getString("type")), rs.getString("content"))))
				.list().stream().collect(Collectors.groupingBy(QuestionRow::formId,
						Collectors.mapping(QuestionRow::question, Collectors.toList())));
		return jdbc.sql("""
				select id, post_report_id, creator_account_id, title, published_at from review_forms
				where post_report_id in (:ids)
				""").param("ids", postReportIds)
				.query((rs, rowNum) -> new ReviewForm(rs.getLong("id"), rs.getLong("post_report_id"),
						rs.getLong("creator_account_id"), rs.getString("title"), instant(rs, "published_at"),
						questions.getOrDefault(rs.getLong("id"), List.of())))
				.list();
	}

	private List<Review> findReviews(List<Long> postReportIds) {
		record AnswerRow(long reviewId, Review.Answer answer) {
		}
		Map<Long, List<Review.Answer>> answers = jdbc.sql("""
				select a.review_submission_id, a.review_question_id, a.star_value, a.text_value
				from review_answers a
				join review_submissions s on s.id = a.review_submission_id
				join review_questions q on q.id = a.review_question_id
				where s.post_report_id in (:ids) and a.deleted_at is null order by q.sort_order, q.id
				""").param("ids", postReportIds)
				.query((rs, rowNum) -> new AnswerRow(rs.getLong("review_submission_id"), new Review.Answer(
						rs.getLong("review_question_id"), rs.getObject("star_value", Integer.class),
						rs.getString("text_value"))))
				.list().stream().collect(Collectors.groupingBy(AnswerRow::reviewId,
						Collectors.mapping(AnswerRow::answer, Collectors.toList())));
		return jdbc.sql("""
				select id, post_report_id, review_form_id, reviewer_account_id, submitted_at
				from review_submissions where post_report_id in (:ids)
				""").param("ids", postReportIds)
				.query((rs, rowNum) -> new Review(rs.getLong("id"), rs.getLong("post_report_id"),
						rs.getLong("review_form_id"), rs.getLong("reviewer_account_id"),
						rs.getObject("submitted_at", OffsetDateTime.class).toInstant(),
						answers.getOrDefault(rs.getLong("id"), List.of())))
				.list();
	}

	private static <T> Map<Long, List<T>> byReport(List<T> items, Function<T, Long> postReportId) {
		return items.stream().collect(Collectors.groupingBy(postReportId));
	}

	private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
		OffsetDateTime time = rs.getObject(column, OffsetDateTime.class);
		return time != null ? time.toInstant() : null;
	}

	private record ReportRow(long id, long negotiateId, Instant openedAt, @Nullable Instant evidenceSubmittedAt) {

		static ReportRow map(ResultSet rs, int rowNum) throws SQLException {
			return new ReportRow(rs.getLong("id"), rs.getLong("negotiate_id"),
					rs.getObject("opened_at", OffsetDateTime.class).toInstant(),
					instant(rs, "evidence_submitted_at"));
		}

	}

}

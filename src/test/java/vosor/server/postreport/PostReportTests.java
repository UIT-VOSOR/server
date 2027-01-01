package vosor.server.postreport;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountApiTest;
import vosor.server.account.AccountFixtures;
import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.ApiClient;
import vosor.server.common.FileStorage.UploadTicket;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.storage.InMemoryObjectStore;
import vosor.server.marketplace.MarketplaceFixtures;
import vosor.server.postreport.application.PostReportOpeningService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;
import static vosor.server.marketplace.MarketplaceFixtures.ids;

/** Post-report (epic #5): mở, soạn form, nộp đánh giá, nộp minh chứng, hoàn tất, công khai. */
@AccountApiTest
class PostReportTests {

	private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0 };

	private static final String FORM = """
			{"title": " Đánh giá chúng tôi ", "questions": [{"type": "STAR", "content": "Mức hài lòng"},
			                                               {"type": "TEXT", "content": "Góp ý"}]}""";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	InMemoryObjectStore store;

	@Autowired
	PostReportOpeningService opening;

	@Autowired
	PostReportModeration moderation;

	@Autowired
	TransactionTemplate transactions;

	ApiClient api;

	AccountFixtures accounts;

	MarketplaceFixtures market;

	Login volunteer;

	String volunteerToken;

	Login sponsor;

	String sponsorToken;

	Login admin;

	long negotiate;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		accounts = new AccountFixtures(jdbc);
		market = new MarketplaceFixtures(jdbc, api);
		volunteer = accounts.account("VOLUNTEER");
		volunteerToken = api.token(volunteer);
		sponsor = accounts.account("SPONSOR");
		sponsorToken = api.token(sponsor);
		admin = accounts.admin();
		negotiate = signedNegotiate("Mùa hè xanh");
	}

	@Nested
	class Opening {

		@Test
		void lastTickOpensPostReportAndNotifiesBothSides() {
			long item = insertItem(negotiate, false);
			assertProblem(view(volunteerToken), HttpStatus.NOT_FOUND, "POST_REPORT_NOT_OPEN");
			assertProblem(saveForm(volunteerToken, FORM), HttpStatus.NOT_FOUND, "POST_REPORT_NOT_OPEN");

			assertThat(api.call(HttpMethod.PUT, "/negotiates/" + negotiate + "/checklist-items/" + item + "/received",
					volunteerToken, "{\"received\": true}")).hasStatusOk();

			awaitEvents();
			MvcTestResult opened = view(sponsorToken);
			assertThat(opened).hasStatusOk();
			assertThat(ApiClient.<Map<String, Object>>read(opened, "$")).containsEntry("negotiateStatus", "SIGNED")
					.containsEntry("myForm", null).containsEntry("partnerForm", null)
					.containsEntry("myFormEditable", true);
			assertParts(opened, "NOT_SUBMITTED", "NOT_SUBMITTED", "NOT_SUBMITTED");
			for (String token : List.of(volunteerToken, sponsorToken)) {
				assertThat(titles(token, "POST_REPORT_OPENED"))
						.containsExactly("Post-report của Negotiate Mùa hè xanh đã mở");
			}
		}

		@Test
		void missingPostReportsAreOpenedOnce() {
			insertItem(negotiate, true);
			long waiting = signedNegotiate("Chưa đủ");
			insertItem(waiting, true);
			insertItem(waiting, false);
			long ended = signedNegotiate("Đã kết thúc");
			insertItem(ended, true);
			jdbc.sql("update negotiates set status = 'COMPLETE' where id = ?").param(ended).update();

			opening.openMissing();
			opening.openMissing();
			opening.open(negotiate);
			opening.open(ended);

			assertThat(jdbc.sql("select negotiate_id from post_reports where negotiate_id in (?, ?, ?)")
					.params(negotiate, waiting, ended).query(Long.class).list()).containsExactly(negotiate);
			assertThat(titles(volunteerToken, "POST_REPORT_OPENED")).hasSize(1);
		}

	}

	@Test
	void outsiderBlockedAndWrongRoleAreRejected() {
		open();
		String outsider = api.token(accounts.account("SPONSOR"));
		assertProblem(view(outsider), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(saveForm(outsider, FORM), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(publish(outsider), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(post(outsider, "/review", "{\"answers\": [{\"questionId\": 1, \"star\": 1}]}"),
				HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(requestUpload(sponsorToken), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(post(sponsorToken, "/evidences", "{\"images\": [{\"uploadKey\": \"a\"}]}"),
				HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(view(null), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED");

		accounts.setStatus(volunteer.id(), "BLOCKED");
		assertProblem(view(volunteerToken), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
		assertProblem(saveForm(volunteerToken, FORM), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
	}

	@Nested
	class FormBuilder {

		@BeforeEach
		void openPostReport() {
			open();
		}

		@Test
		void draftIsEditableAndHiddenFromPartner() {
			MvcTestResult saved = saveForm(volunteerToken, FORM);
			assertThat(saved).hasStatusOk();
			assertThat(ApiClient.<Map<String, Object>>read(saved, "$.myForm"))
					.containsEntry("title", "Đánh giá chúng tôi").containsEntry("publishedAt", null);
			saved = saveForm(volunteerToken, FORM.replace("Góp ý", "Điều cần cải thiện"));

			assertThat(ApiClient.<Boolean>read(saved, "$.myFormEditable")).isTrue();
			assertThat(ApiClient.<List<String>>read(saved, "$.myForm.questions[*].content"))
					.containsExactly("Mức hài lòng", "Điều cần cải thiện");
			MvcTestResult partnerView = view(sponsorToken);
			assertThat(ApiClient.<Object>read(partnerView, "$.partnerForm")).isNull();
			// Kể cả khi đoán được id câu hỏi của bản nháp
			assertProblem(post(sponsorToken, "/review", answers(ids(saved, "$.myForm.questions[*].id"), 5, "Tốt")),
					HttpStatus.CONFLICT, "PARTNER_FORM_MISSING");
			assertThat(titles(sponsorToken, "NEGOTIATE_UPDATE")).isEmpty();
		}

		@Test
		void publishingNeedsConfirmationAndDraft() {
			assertProblem(publish(volunteerToken), HttpStatus.CONFLICT, "REVIEW_FORM_MISSING");
			saveForm(volunteerToken, FORM);

			for (String json : List.of("{}", "{\"confirmed\": false}")) {
				MvcTestResult rejected = post(volunteerToken, "/form/publish", json);
				assertProblem(rejected, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
				assertThat(rejected).bodyText().contains("bạn không thể sửa form đánh giá này nữa");
			}
			assertThat(ApiClient.<Boolean>read(view(volunteerToken), "$.myFormEditable")).isTrue();
			assertThat(ApiClient.<Object>read(view(sponsorToken), "$.partnerForm")).isNull();
		}

		@Test
		void publishedFormIsLockedAndVisibleToPartner() {
			saveForm(volunteerToken, FORM);
			MvcTestResult published = publish(volunteerToken);

			assertThat(published).hasStatusOk();
			assertThat(ApiClient.<Boolean>read(published, "$.myFormEditable")).isFalse();
			assertThat(ApiClient.<String>read(published, "$.myForm.publishedAt")).isNotNull();
			assertProblem(saveForm(volunteerToken, FORM), HttpStatus.CONFLICT, "REVIEW_FORM_LOCKED");
			assertThat(ApiClient.<List<String>>read(view(sponsorToken), "$.partnerForm.questions[*].type"))
					.containsExactly("STAR", "TEXT");

			// Công bố lại không đổi gì, không thông báo thêm; form của bên kia vẫn soạn được
			assertThat(ApiClient.<String>read(publish(volunteerToken), "$.myForm.publishedAt"))
					.isEqualTo(read(published, "$.myForm.publishedAt"));
			assertThat(saveForm(sponsorToken, FORM)).hasStatusOk();
			assertThat(titles(sponsorToken, "NEGOTIATE_UPDATE"))
					.containsExactly("Đối tác đã công bố form đánh giá trong Negotiate Mùa hè xanh");
		}

		@Test
		void validatesContent() {
			String question = "{\"type\": \"STAR\", \"content\": \"A\"}";
			for (String json : List.of("{\"title\": \" \", \"questions\": [" + question + "]}",
					"{\"title\": \"" + "a".repeat(256) + "\", \"questions\": [" + question + "]}",
					"{\"title\": \"A\", \"questions\": []}", "{\"title\": \"A\"}",
					"{\"title\": \"A\", \"questions\": [null]}",
					"{\"title\": \"A\", \"questions\": [{\"type\": \"STAR\", \"content\": \" \"}]}",
					"{\"title\": \"A\", \"questions\": [{\"content\": \"A\"}]}",
					"{\"title\": \"A\", \"questions\": [{\"type\": \"TEXT\", \"content\": \"" + "a".repeat(501)
							+ "\"}]}",
					"{\"title\": \"A\", \"questions\": ["
							+ String.join(",", IntStream.range(0, 21).mapToObj(i -> question).toList()) + "]}")) {
				assertProblem(saveForm(volunteerToken, json), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			}
		}

	}

	@Nested
	class Reviews {

		@BeforeEach
		void openPostReport() {
			open();
		}

		@Test
		void needsPartnerFormAndIsSubmittedOnce() {
			publishForm(volunteerToken);
			assertProblem(post(volunteerToken, "/review", answers(List.of(1L, 2L), 5, "Tốt")), HttpStatus.CONFLICT,
					"PARTNER_FORM_MISSING");

			List<Long> questions = questionIds(sponsorToken);
			MvcTestResult submitted = post(sponsorToken, "/review", answers(questions, 4, " Rất tốt "));

			assertThat(submitted).hasStatus(HttpStatus.CREATED);
			assertParts(submitted, "SUBMITTED", "NOT_SUBMITTED", "NOT_SUBMITTED");
			assertThat(ApiClient.<List<Map<String, Object>>>read(view(volunteerToken), "$.partnerReview.answers"))
					.satisfiesExactly(answer -> assertThat(answer).containsEntry("star", 4).containsEntry("text", null),
							answer -> assertThat(answer).containsEntry("star", null).containsEntry("text", "Rất tốt"));
			assertProblem(post(sponsorToken, "/review", answers(questions, 1, "Đổi ý")), HttpStatus.CONFLICT,
					"PART_ALREADY_SUBMITTED");
		}

		@Test
		void validatesAnswers() {
			publishForm(volunteerToken);
			List<Long> questions = questionIds(sponsorToken);
			long star = questions.get(0);
			long text = questions.get(1);
			String starAnswer = "{\"questionId\": %d, \"star\": 5}".formatted(star);

			assertRejected("VALIDATION_FAILED", "");
			assertRejected("VALIDATION_FAILED", starAnswer.replace("5}", "6}"));
			assertRejected("VALIDATION_FAILED", starAnswer.replace("5}", "0}"));
			assertRejected("VALIDATION_FAILED",
					"{\"questionId\": %d, \"text\": \"%s\"}".formatted(text, "a".repeat(2001)));
			assertRejected("ANSWER_REQUIRED", starAnswer);
			assertRejected("ANSWER_REQUIRED", starAnswer + ", {\"questionId\": %d, \"text\": \" \"}".formatted(text));
			assertRejected("ANSWER_MISMATCH", starAnswer + ", {\"questionId\": %d, \"star\": 5}".formatted(text));
			assertRejected("ANSWER_MISMATCH", starAnswer + ", " + starAnswer);
			assertParts(view(sponsorToken), "NOT_SUBMITTED", "NOT_SUBMITTED", "NOT_SUBMITTED");
		}

		private void assertRejected(String code, String answers) {
			assertProblem(post(sponsorToken, "/review", "{\"answers\": [" + answers + "]}"), HttpStatus.BAD_REQUEST,
					code);
		}

	}

	@Nested
	class Evidences {

		@BeforeEach
		void openPostReport() {
			open();
		}

		@Test
		void volunteerSubmitsImagesOnce() {
			MvcTestResult submitted = submitEvidences(upload(PNG), upload(PNG));

			assertThat(submitted).hasStatus(HttpStatus.CREATED);
			assertParts(submitted, "NOT_SUBMITTED", "NOT_SUBMITTED", "SUBMITTED");
			assertThat(ApiClient.<List<Map<String, Object>>>read(submitted, "$.evidence.images")).hasSize(2)
					.allSatisfy(image -> assertThat(image).containsEntry("caption", "Băng rôn"))
					.allSatisfy(image -> assertThat((String) image.get("url")).contains("/evidence/" + volunteer.id()));
			assertProblem(requestUpload(volunteerToken), HttpStatus.CONFLICT, "PART_ALREADY_SUBMITTED");
			assertProblem(submitEvidences("bất kỳ"), HttpStatus.CONFLICT, "PART_ALREADY_SUBMITTED");
		}

		@Test
		void rejectsInvalidFiles() {
			for (String body : List.of("{\"contentType\": \"application/pdf\", \"size\": 100}",
					"{\"contentType\": \"image/png\", \"size\": 5242881}")) {
				assertProblem(post(volunteerToken, "/evidence-uploads", body), HttpStatus.BAD_REQUEST, "INVALID_FILE");
			}
			String valid = upload(PNG);
			assertProblem(submitEvidences(valid, upload("không phải ảnh".getBytes())), HttpStatus.BAD_REQUEST,
					"INVALID_FILE");
			// Một ảnh hỏng thì không lưu ảnh nào, kể cả trong kho file
			assertThat(store.contains(valid.substring("pending/".length()))).isFalse();
			assertThat(evidenceCount()).isZero();

			String key = upload(PNG);
			assertProblem(submitEvidences(key, key), HttpStatus.BAD_REQUEST, "DUPLICATE_UPLOAD");
			assertProblem(submitEvidences(), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			assertProblem(submitEvidences(IntStream.range(0, 21).mapToObj(String::valueOf).toArray(String[]::new)),
					HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			assertThat(submitEvidences(key)).hasStatus(HttpStatus.CREATED);
		}

		/** Nhấn Nộp hai lần cùng lúc: chỉ một lần được lưu. */
		@RepeatedTest(3)
		void concurrentSubmissionsAreSavedOnce() throws Exception {
			String first = upload(PNG);
			String second = upload(PNG);

			List<MvcTestResult> results = runTogether(
					List.of(() -> submitEvidences(first), () -> submitEvidences(second)));

			assertThat(results).extracting(result -> result.getResponse().getStatus()).containsExactlyInAnyOrder(201,
					409);
			assertThat(evidenceCount()).isEqualTo(1);
			assertThat(List.of(first, second)).filteredOn(key -> store.contains(key.substring("pending/".length())))
					.hasSize(1);
		}

	}

	@Nested
	class Completion {

		@BeforeEach
		void openWithForms() {
			open();
			publishForm(volunteerToken);
			publishForm(sponsorToken);
		}

		@Test
		void thirdPartCompletesNegotiate() {
			// Quá hạn vẫn nộp được, hệ thống không tự xử lý (BR19)
			jdbc.sql("update negotiates set completion_deadline = date '2026-01-01' where id = ?").param(negotiate)
					.update();
			submitEvidences(upload(PNG));
			submitReview(volunteerToken);
			assertThat(ApiClient.<String>read(view(volunteerToken), "$.negotiateStatus")).isEqualTo("SIGNED");

			MvcTestResult last = submitReview(sponsorToken);

			assertThat(ApiClient.<String>read(last, "$.negotiateStatus")).isEqualTo("COMPLETE");
			assertThat(jdbc.sql("select complete_source, completed_at is not null as done from negotiates where id = ?")
					.param(negotiate).query().singleRow()).containsEntry("complete_source", "BOTH_SUBMITTED")
					.containsEntry("done", true);
			for (String token : List.of(volunteerToken, sponsorToken)) {
				assertThat(titles(token, "NEGOTIATE_UPDATE")).contains("Negotiate Mùa hè xanh đã Complete");
			}
			assertProblem(saveForm(volunteerToken, FORM), HttpStatus.CONFLICT, "NEGOTIATE_NOT_SIGNED");
			assertProblem(submitEvidences("a"), HttpStatus.CONFLICT, "NEGOTIATE_NOT_SIGNED");
		}

		/** Hai phần cuối nộp cùng lúc: không bên nào bỏ sót phần của bên kia. */
		@RepeatedTest(5)
		void lastTwoPartsTogetherComplete() throws Exception {
			submitEvidences(upload(PNG));

			List<MvcTestResult> results = runTogether(
					List.of(() -> submitReview(volunteerToken), () -> submitReview(sponsorToken)));

			assertThat(results).allSatisfy(result -> assertThat(result).hasStatus(HttpStatus.CREATED));
			assertThat(ApiClient.<String>read(view(volunteerToken), "$.negotiateStatus")).isEqualTo("COMPLETE");
		}

	}

	/** Quản trị viên xóa phần vi phạm: cảnh cáo tự động, không phải nộp lại (D-26). */
	@Nested
	class Moderation {

		@BeforeEach
		void submitTwoParts() {
			open();
			publishForm(volunteerToken);
			publishForm(sponsorToken);
			submitReview(sponsorToken);
			submitEvidences(upload(PNG));
		}

		@Test
		void removedAnswerWarnsReviewerWithoutResubmission() {
			List<Long> questions = questionIds(sponsorToken);

			removeAnswer(answerId(sponsor, "text_value"), volunteer);

			assertWarned(sponsor, "Nội dung đánh giá trong Post-report vi phạm quy định và đã bị xóa.");
			assertThat(titles(sponsorToken, "WARNING")).containsExactly("Tài khoản của bạn đã bị cảnh cáo");
			MvcTestResult view = view(sponsorToken);
			assertParts(view, "SUBMITTED", "NOT_SUBMITTED", "SUBMITTED");
			assertThat(ids(view, "$.myReview.answers[*].questionId")).containsExactly(questions.get(0));
			assertProblem(post(sponsorToken, "/review", answers(questions, 1, "Mới")), HttpStatus.CONFLICT,
					"PART_ALREADY_SUBMITTED");
			assertThat(publicReview(sponsor)).contains("Mức hài lòng").doesNotContain("Góp ý", "Tốt");
		}

		@Test
		void removedImageWarnsVolunteerAndStillCountsForCompletion() {
			long image = ids(view(volunteerToken), "$.evidence.images[*].id").getFirst();

			removeEvidence(image);

			assertWarned(volunteer, "Hình ảnh minh chứng trong Post-report vi phạm quy định và đã bị xóa.");
			assertParts(view(volunteerToken), "NOT_SUBMITTED", "SUBMITTED", "SUBMITTED");
			assertThat(ApiClient.<List<Object>>read(view(volunteerToken), "$.evidence.images")).isEmpty();
			assertProblem(requestUpload(volunteerToken), HttpStatus.CONFLICT, "PART_ALREADY_SUBMITTED");
			assertThat(ApiClient.<String>read(submitReview(volunteerToken), "$.negotiateStatus"))
					.isEqualTo("COMPLETE");
			// Xóa được cả khi đã Complete
			removeAnswer(answerId(volunteer, "text_value"), sponsor);
			assertThat(ApiClient.<String>read(view(volunteerToken), "$.negotiateStatus")).isEqualTo("COMPLETE");
		}

		/** Mỗi bên tối đa một cảnh cáo cho mỗi Post-report, dù bị xóa cả ảnh lẫn văn bản. */
		@Test
		void eachSideIsWarnedOncePerPostReport() {
			submitReview(volunteerToken);
			removeEvidence(ids(view(volunteerToken), "$.evidence.images[*].id").getFirst());
			removeAnswer(answerId(volunteer, "text_value"), sponsor);
			assertWarned(volunteer, "Hình ảnh minh chứng trong Post-report vi phạm quy định và đã bị xóa.");
			assertThat(ApiClient.<List<Object>>read(view(volunteerToken), "$.myReview.answers")).hasSize(1);

			removeAnswer(answerId(sponsor, "text_value"), volunteer);
			assertWarned(sponsor, "Nội dung đánh giá trong Post-report vi phạm quy định và đã bị xóa.");

			// Post-report khác thì cảnh cáo riêng
			negotiate = signedNegotiate("Chương trình khác");
			open();
			submitEvidences(upload(PNG));
			removeEvidence(ids(view(volunteerToken), "$.evidence.images[*].id").getFirst());
			assertThat(warningCount(volunteer)).isEqualTo(2);
		}

		@RepeatedTest(3)
		void concurrentRemovalsWarnOnce() throws Exception {
			submitReview(volunteerToken);
			long image = ids(view(volunteerToken), "$.evidence.images[*].id").getFirst();
			long answer = answerId(volunteer, "text_value");

			runTogether(List.of(Executors.callable(() -> removeEvidence(image)),
					Executors.callable(() -> removeAnswer(answer, sponsor))));

			assertThat(warningCount(volunteer)).isEqualTo(1);
		}

		private long warningCount(Login account) {
			return jdbc.sql("select count(*) from warnings where account_id = ?").param(account.id())
					.query(Long.class).single();
		}

		@Test
		void onlyExistingTextAndImagesAreRemovedOnce() {
			long star = answerId(sponsor, "star_value");
			assertThatThrownBy(() -> removeAnswer(star, volunteer)).isInstanceOf(ResourceNotFoundException.class);
			long image = ids(view(volunteerToken), "$.evidence.images[*].id").getFirst();
			removeEvidence(image);
			long report = jdbc.sql("select id from violation_reports where target_evidence_id = ?").param(image)
					.query(Long.class).single();

			assertThatThrownBy(() -> transactions
					.executeWithoutResult(status -> moderation.removeEvidence(image, admin.id(), report)))
					.isInstanceOf(ResourceNotFoundException.class);

			assertThat(jdbc.sql("select count(*) from warnings where account_id in (?, ?)")
					.params(volunteer.id(), sponsor.id()).query(Long.class).single()).isEqualTo(1);
		}

		private String publicReview(Login organization) {
			return read(api.call(HttpMethod.GET, "/organizations/" + organization.id() + "/post-reports", null, null),
					"$.content[0].sponsorReview").toString();
		}

	}

	@Nested
	class PublicResults {

		@Test
		void submittedPartsAreShownOnBothPortfoliosToGuests() {
			open();
			publishForm(volunteerToken);
			assertThat(publicReports(volunteer, "")).isEmpty();

			submitReview(sponsorToken);
			submitEvidences(upload(PNG));

			for (Login party : List.of(volunteer, sponsor)) {
				assertThat(publicReports(party, "")).singleElement().satisfies(report -> {
					assertThat(report).containsEntry("volunteerReview", null);
					assertThat(report.get("proposal")).asString().contains("Mùa hè xanh");
					assertThat(report.get("sponsorReview")).asString().contains("Đánh giá chúng tôi", "Mức hài lòng",
							"Tốt");
					assertThat((List<?>) report.get("evidences")).hasSize(1);
				});
			}
			assertThat(publicReports(accounts.account("SPONSOR"), "")).isEmpty();
			assertProblem(api.call(HttpMethod.GET, "/organizations/999999999/post-reports", null, null),
					HttpStatus.NOT_FOUND, "NOT_FOUND");
		}

		@Test
		void newestFirstWithCursor() {
			List<Long> negotiates = new ArrayList<>();
			for (String name : List.of("A", "B", "C")) {
				negotiate = signedNegotiate(name);
				negotiates.add(negotiate);
				open();
				submitEvidences(upload(PNG));
			}
			MvcTestResult first = api.call(HttpMethod.GET,
					"/organizations/" + volunteer.id() + "/post-reports?size=2", null, null);
			assertThat(ApiClient.<List<String>>read(first, "$.content[*].proposal.name")).containsExactly("C", "B");
			assertThat(publicReports(volunteer, "?size=2&cursor=" + read(first, "$.nextCursor")))
					.extracting(report -> ((Map<?, ?>) report.get("proposal")).get("name")).isEqualTo(List.of("A"));
		}

		private List<Map<String, Object>> publicReports(Login organization, String query) {
			MvcTestResult result = api.call(HttpMethod.GET,
					"/organizations/" + organization.id() + "/post-reports" + query, null, null);
			assertThat(result).hasStatusOk();
			return read(result, "$.content");
		}

	}

	// --- Hỗ trợ ---

	private long signedNegotiate(String proposalName) {
		long id = market.negotiate(volunteerToken, market.proposal(volunteer, proposalName), sponsor, sponsorToken);
		jdbc.sql("""
				update negotiates set status = 'SIGNED', volunteer_decision = 1, sponsor_decision = 1,
				       signed_at = now(), completion_deadline = date '2027-06-01'
				where id = ?
				""").param(id).update();
		return id;
	}

	private long insertItem(long negotiateId, boolean received) {
		return jdbc.sql("""
				insert into checklist_items (negotiate_id, type, description, quantity, is_received)
				values (?, 'IN_KIND', 'Nước suối', 1, ?) returning id
				""").params(negotiateId, received).query(Long.class).single();
	}

	private void open() {
		insertItem(negotiate, true);
		opening.open(negotiate);
	}

	/** Báo cáo mà việc xóa phải gắn vào; màn hình xử lý báo cáo thuộc #87. */
	private long report(String type, String column, long targetId, Login reporter) {
		return jdbc.sql("insert into violation_reports (reporter_account_id, target_type, " + column + """
				, reason) values (?, cast(? as report_target_type), ?, 'Vi phạm') returning id
				""").params(reporter.id(), type, targetId).query(Long.class).single();
	}

	private long answerId(Login reviewer, String column) {
		return jdbc.sql("""
				select a.id from review_answers a join review_submissions s on s.id = a.review_submission_id
				where s.reviewer_account_id = ? and a.""" + column + " is not null").param(reviewer.id())
				.query(Long.class).single();
	}

	private void removeAnswer(long answerId, Login reporter) {
		long report = report("POST_REPORT_ANSWER", "target_answer_id", answerId, reporter);
		transactions.executeWithoutResult(status -> moderation.removeAnswer(answerId, admin.id(), report));
	}

	private void removeEvidence(long evidenceId) {
		long report = report("POST_REPORT_EVIDENCE", "target_evidence_id", evidenceId, sponsor);
		transactions.executeWithoutResult(status -> moderation.removeEvidence(evidenceId, admin.id(), report));
	}

	private void assertWarned(Login account, String message) {
		assertThat(jdbc.sql("""
				select w.message from warnings w join accounts a on a.id = w.account_id
				where a.id = ? and a.status = 'WARNED' and w.admin_id = ? and w.reason = 'VIOLATION_REPORT'
				  and w.expires_at = w.started_at + interval '7 days'
				""").params(account.id(), admin.id()).query(String.class).list()).containsExactly(message);
	}

	private long evidenceCount() {
		return jdbc.sql("""
				select count(*) from post_report_evidences e join post_reports p on p.id = e.post_report_id
				where p.negotiate_id = ?
				""").param(negotiate).query(Long.class).single();
	}

	private MvcTestResult view(String token) {
		return call(HttpMethod.GET, "", token, null);
	}

	private MvcTestResult saveForm(String token, String json) {
		return call(HttpMethod.PUT, "/form", token, json);
	}

	private MvcTestResult publish(String token) {
		return post(token, "/form/publish", "{\"confirmed\": true}");
	}

	/** Soạn rồi công bố. */
	private void publishForm(String token) {
		assertThat(saveForm(token, FORM)).hasStatusOk();
		assertThat(publish(token)).hasStatusOk();
	}

	private MvcTestResult post(String token, String path, String json) {
		return call(HttpMethod.POST, path, token, json);
	}

	private MvcTestResult call(HttpMethod method, String path, String token, String json) {
		return api.call(method, "/negotiates/" + negotiate + "/post-report" + path, token, json);
	}

	private List<Long> questionIds(String token) {
		return ids(view(token), "$.partnerForm.questions[*].id");
	}

	private MvcTestResult submitReview(String token) {
		return post(token, "/review", answers(questionIds(token), 5, "Tốt"));
	}

	private static String answers(List<Long> questions, int star, String text) {
		return """
				{"answers": [{"questionId": %d, "star": %d}, {"questionId": %d, "text": "%s"}]}"""
				.formatted(questions.get(0), star, questions.get(1), text);
	}

	private MvcTestResult requestUpload(String token) {
		return post(token, "/evidence-uploads", "{\"contentType\": \"image/png\", \"size\": %d}".formatted(PNG.length));
	}

	/** @return khóa tạm của ảnh đã tải lên */
	private String upload(byte[] content) {
		MvcTestResult ticket = requestUpload(volunteerToken);
		assertThat(ticket).hasStatus(HttpStatus.CREATED);
		String key = read(ticket, "$.uploadKey");
		store.upload(new UploadTicket(key, null, "image/png", null), content);
		return key;
	}

	private MvcTestResult submitEvidences(String... uploadKeys) {
		return post(volunteerToken, "/evidences", "{\"images\": [" + String.join(",", List.of(uploadKeys).stream()
				.map(key -> "{\"uploadKey\": \"%s\", \"caption\": \" Băng rôn \"}".formatted(key)).toList()) + "]}");
	}

	private static void assertParts(MvcTestResult result, String mine, String partner, String evidence) {
		assertThat(ApiClient.<String>read(result, "$.myReview.status")).isEqualTo(mine);
		assertThat(ApiClient.<String>read(result, "$.partnerReview.status")).isEqualTo(partner);
		assertThat(ApiClient.<String>read(result, "$.evidence.status")).isEqualTo(evidence);
	}

	private void awaitEvents() {
		await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.sql("""
				select count(*) from event_publication where completion_date is null
				  and (event_type like 'vosor.server.negotiate.%' or event_type like 'vosor.server.postreport.%')
				""").query(Long.class).single() == 0);
	}

	private List<String> titles(String token, String type) {
		awaitEvents();
		return read(api.call(HttpMethod.GET, "/me/notifications", token, null),
				"$.content[?(@.type == '" + type + "')].title");
	}

	private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
		try (ExecutorService executor = Executors.newFixedThreadPool(tasks.size())) {
			List<T> results = new ArrayList<>();
			for (Future<T> result : executor.invokeAll(tasks)) {
				results.add(result.get());
			}
			return results;
		}
	}

}

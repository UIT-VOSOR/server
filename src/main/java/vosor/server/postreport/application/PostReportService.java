package vosor.server.postreport.application;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.FileStorage;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.TextInput;
import vosor.server.negotiate.NegotiateCompletion;
import vosor.server.negotiate.NegotiateDirectory;
import vosor.server.negotiate.NegotiateInfo;
import vosor.server.portfolio.ProposalInfo;
import vosor.server.portfolio.ProposalPackageCatalog;
import vosor.server.postreport.ReviewFormPublishedEvent;
import vosor.server.postreport.application.PostReportAccess.Opened;
import vosor.server.postreport.application.PostReportDetails.Image;
import vosor.server.postreport.application.PublicPostReport.PublicAnswer;
import vosor.server.postreport.application.PublicPostReport.PublicReview;
import vosor.server.postreport.application.port.PostReportRepository;

/** Xem Post-report, soạn form và nộp đánh giá (UC33), kết quả công khai trên portfolio (UC06-BR4). */
@Service
@Transactional
public class PostReportService {

	private final PostReportAccess access;

	private final PostReportRepository postReports;

	private final NegotiateCompletion completion;

	private final NegotiateDirectory negotiates;

	private final OrganizationDirectory organizations;

	private final ProposalPackageCatalog catalog;

	private final FileStorage files;

	private final ApplicationEventPublisher events;

	PostReportService(PostReportAccess access, PostReportRepository postReports, NegotiateCompletion completion,
			NegotiateDirectory negotiates, OrganizationDirectory organizations, ProposalPackageCatalog catalog,
			FileStorage files, ApplicationEventPublisher events) {
		this.access = access;
		this.postReports = postReports;
		this.completion = completion;
		this.negotiates = negotiates;
		this.organizations = organizations;
		this.catalog = catalog;
		this.files = files;
		this.events = events;
	}

	@Transactional(readOnly = true)
	public PostReportDetails get(AuthenticatedUser user, long negotiateId) {
		Opened opened = access.require(user, negotiateId);
		NegotiateInfo negotiate = opened.negotiate();
		PostReport postReport = opened.postReport();
		long partnerId = opened.partnerOf(user);
		Optional<ReviewForm> myForm = postReport.formBy(user.id());
		Optional<ReviewForm> partnerForm = postReport.publishedFormBy(partnerId);
		return new PostReportDetails(negotiateId, negotiate.status(), negotiate.completionDeadline(),
				postReport.openedAt(), myForm.orElse(null), myForm.filter(ReviewForm::isPublished).isEmpty(),
				partnerForm.orElse(null), postReport.reviewStatus(user.id()),
				postReport.reviewBy(user.id()).orElse(null),
				postReport.reviewStatus(partnerId), postReport.reviewBy(partnerId).orElse(null),
				postReport.evidenceStatus(), postReport.evidenceSubmittedAt(),
				images(postReport));
	}

	/** UC33-BR2: tạo hoặc sửa bản nháp. Đối tác chưa thấy form cho tới khi công bố. */
	public void saveForm(AuthenticatedUser user, long negotiateId, FormContent content) {
		PostReport postReport = access.lockSigned(user, negotiateId).postReport();
		Optional<ReviewForm> form = postReport.formBy(user.id());
		if (form.isEmpty()) {
			postReports.createForm(postReport.id(), user.id(), content);
			return;
		}
		if (form.get().isPublished()) {
			throw new BusinessException(HttpStatus.CONFLICT, "REVIEW_FORM_LOCKED",
					"Form đánh giá đã được công bố nên không sửa được nữa.");
		}
		postReports.replaceForm(form.get().id(), content);
	}

	/** Công bố form cho đối tác, không hoàn tác được (D-26). Công bố lại thì không đổi gì. */
	public void publishForm(AuthenticatedUser user, long negotiateId) {
		Opened opened = access.lockSigned(user, negotiateId);
		ReviewForm form = opened.postReport().formBy(user.id())
				.orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "REVIEW_FORM_MISSING",
						"Bạn chưa soạn form đánh giá."));
		if (!form.isPublished()) {
			postReports.publishForm(form.id());
			events.publishEvent(new ReviewFormPublishedEvent(form.id(), negotiateId,
					opened.negotiate().proposalId(), opened.partnerOf(user)));
		}
	}

	/** UC33-BR3. Phải trả lời mọi câu, chỉ nộp một lần. */
	public void submitReview(AuthenticatedUser user, long negotiateId, List<Review.Answer> answers) {
		Opened opened = access.lockSigned(user, negotiateId);
		PostReport postReport = opened.postReport();
		ReviewForm form = postReport.publishedFormBy(opened.partnerOf(user))
				.orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "PARTNER_FORM_MISSING",
						"Đối tác chưa công bố form đánh giá."));
		if (postReport.reviewStatus(user.id()) == PartStatus.SUBMITTED) {
			throw alreadySubmitted();
		}
		List<Review.Answer> accepted = validate(form.questions(), answers);
		postReports.addAnswers(postReports.createReview(postReport.id(), form.id(), user.id()), accepted);
		completeIfDone(opened.negotiate());
	}

	/** UC33-BR6. Gọi trong giao dịch đã khóa Negotiate, sau khi ghi phần vừa nộp. */
	void completeIfDone(NegotiateInfo negotiate) {
		PostReport current = postReports.findByNegotiate(negotiate.id()).orElseThrow();
		if (current.isComplete(negotiate.volunteerAccountId(), negotiate.sponsorAccountId())) {
			completion.completeBySubmissions(negotiate.id());
		}
	}

	static BusinessException alreadySubmitted() {
		return new BusinessException(HttpStatus.CONFLICT, "PART_ALREADY_SUBMITTED",
				"Phần này đã được nộp nên không sửa hay nộp lại được.");
	}

	private static List<Review.Answer> validate(List<ReviewForm.Question> questions, List<Review.Answer> answers) {
		Set<Long> expected = questions.stream().map(ReviewForm.Question::id).collect(Collectors.toSet());
		if (answers.stream().anyMatch(answer -> !expected.contains(answer.questionId()))) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "ANSWER_MISMATCH",
					"Có câu trả lời không thuộc form của đối tác.");
		}
		Set<Long> answered = new HashSet<>();
		if (!answers.stream().allMatch(answer -> answered.add(answer.questionId()))) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "ANSWER_MISMATCH",
					"Mỗi câu hỏi chỉ được có một câu trả lời.");
		}
		Map<Long, Review.Answer> byQuestion = answers.stream()
				.collect(Collectors.toMap(Review.Answer::questionId, Function.identity()));
		return questions.stream().map(question -> validate(question, byQuestion.get(question.id()))).toList();
	}

	private static Review.Answer validate(ReviewForm.Question question, Review.@Nullable Answer answer) {
		Integer star = answer != null ? answer.star() : null;
		String text = answer != null ? TextInput.blankToNull(answer.text()) : null;
		boolean isStar = question.type() == QuestionType.STAR;
		if (isStar ? text != null : star != null) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "ANSWER_MISMATCH",
					"Câu trả lời không đúng loại của câu hỏi.");
		}
		if (isStar ? star == null : text == null) {
			// MSG 1
			throw new BusinessException(HttpStatus.BAD_REQUEST, "ANSWER_REQUIRED",
					"Vui lòng nhập đầy đủ các trường bắt buộc.");
		}
		return new Review.Answer(question.id(), star, text);
	}

	/** Khách cũng xem được; tổ chức chưa xác thực email thì 404 như portfolio (UC06-BR1). */
	@Transactional(readOnly = true)
	public CursorPage<PublicPostReport> listPublic(long accountId, CursorPageRequest page) {
		Organization party = organizations.findPublic(accountId)
				.orElseThrow(() -> new ResourceNotFoundException("tổ chức", accountId));
		CursorPage<PostReport> found = postReports.findWithContent(negotiates.findSignedIds(party), page);
		Map<Long, NegotiateInfo> infos = negotiates
				.find(found.content().stream().map(PostReport::negotiateId).toList());
		Map<Long, Organization> parties = organizations.findByAccountIds(infos.values().stream()
				.flatMap(info -> Stream.of(info.volunteerAccountId(), info.sponsorAccountId()))
				.collect(Collectors.toSet()));
		Map<Long, ProposalInfo> proposals = catalog
				.findProposals(infos.values().stream().map(NegotiateInfo::proposalId).collect(Collectors.toSet()));
		return found.map(postReport -> {
			NegotiateInfo info = infos.get(postReport.negotiateId());
			return new PublicPostReport(postReport.id(), info.proposalId(), proposals.get(info.proposalId()).name(),
					parties.get(info.volunteerAccountId()), parties.get(info.sponsorAccountId()),
					postReport.openedAt(), publicReview(postReport, info.volunteerAccountId()),
					publicReview(postReport, info.sponsorAccountId()), images(postReport));
		});
	}

	/** Mọi câu trả lời đã bị xóa thì coi như không có đánh giá để hiển thị. */
	private static @Nullable PublicReview publicReview(PostReport postReport, long reviewerAccountId) {
		return postReport.reviewBy(reviewerAccountId).filter(review -> !review.answers().isEmpty()).map(review -> {
			ReviewForm form = postReport.forms().stream().filter(candidate -> candidate.id() == review.formId())
					.findFirst().orElseThrow();
			Map<Long, Review.Answer> answers = review.answers().stream()
					.collect(Collectors.toMap(Review.Answer::questionId, Function.identity()));
			return new PublicReview(form.title(), review.submittedAt(),
					form.questions().stream().filter(question -> answers.containsKey(question.id()))
							.map(question -> new PublicAnswer(question.type(), question.content(),
									answers.get(question.id()).star(), answers.get(question.id()).text()))
							.toList());
		}).orElse(null);
	}

	private List<Image> images(PostReport postReport) {
		return postReport.evidences().stream().map(evidence -> new Image(evidence.id(),
				files.createDownloadUrl(evidence.imageKey(), null), evidence.caption())).toList();
	}

}

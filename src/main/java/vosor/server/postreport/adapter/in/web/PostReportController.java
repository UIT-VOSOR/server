package vosor.server.postreport.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.postreport.application.EvidenceService;
import vosor.server.postreport.application.PostReportService;

@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Post-report", description = "Form đánh giá, đánh giá hai chiều, minh chứng trả quyền lợi")
class PostReportController {

	private static final String SIGNED_RULES = """
			Chỉ khi Negotiate đang Signed và Post-report đã mở. Mã lỗi chung: VALIDATION_FAILED (400), NOT_FOUND, \
			POST_REPORT_NOT_OPEN (404), NEGOTIATE_NOT_SIGNED (409).\s""";

	private static final String COMPLETE_RULE = """
			Nộp xong mà đủ ba phần thì Negotiate chuyển Complete ngay (BR25).\s""";

	private final PostReportService postReports;

	private final EvidenceService evidences;

	PostReportController(PostReportService postReports, EvidenceService evidences) {
		this.postReports = postReports;
		this.evidences = evidences;
	}

	@GetMapping("/organizations/{accountId}/post-reports")
	@SecurityRequirements
	@Operation(summary = "Kết quả Post-report của một tổ chức", description = """
			Mọi phần đã nộp trong các Negotiate mà tổ chức tham gia, mới mở trước (UC06, BR12); phần bị xóa do vi phạm \
			không hiện. Không cần đăng nhập. Mã lỗi: INVALID_CURSOR (400), NOT_FOUND (404, không tồn tại hoặc chưa xác \
			thực email).""")
	CursorPage<PublicPostReportResponse> list(@PathVariable long accountId, CursorPageRequest page) {
		return postReports.listPublic(accountId, page).map(PublicPostReportResponse::of);
	}

	@GetMapping("/negotiates/{negotiateId}/post-report")
	@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
	@Operation(summary = "Xem Post-report của Negotiate (UC33)", description = """
			Chỉ hai bên của Negotiate; xem được cả khi đã Complete. Mã lỗi: NOT_FOUND, POST_REPORT_NOT_OPEN (404, \
			checklist chưa tick đủ; Post-report mở vài giây sau lần tick cuối).""")
	PostReportResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId) {
		return PostReportResponse.of(postReports.get(user, negotiateId));
	}

	@PutMapping("/negotiates/{negotiateId}/post-report/form")
	@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
	@Operation(summary = "Soạn form đánh giá về mình (UC33)", description = """
			Tạo bản nháp, hoặc thay toàn bộ bản nháp đã lưu. Đối tác chưa thấy form cho tới khi công bố; công bố rồi thì \
			không sửa được nữa.\s"""
			+ SIGNED_RULES + "Riêng: REVIEW_FORM_LOCKED (409).")
	PostReportResponse saveForm(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId,
			@Valid @RequestBody ReviewFormRequest request) {
		postReports.saveForm(user, negotiateId, request.toContent());
		return PostReportResponse.of(postReports.get(user, negotiateId));
	}

	@PostMapping("/negotiates/{negotiateId}/post-report/form/publish")
	@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
	@Operation(summary = "Công bố form đánh giá về mình (UC33)", description = """
			Đối tác được thông báo, xem và điền được form từ lúc này. Không hoàn tác và không sửa được form nữa, nên \
			client phải hiện hộp thoại xác nhận trước, rồi gửi confirmed = true; thiếu thì bị từ chối \
			(VALIDATION_FAILED). Công bố lại thì không đổi gì.\s""" + SIGNED_RULES
			+ "Riêng: REVIEW_FORM_MISSING (409, chưa lưu bản nháp).")
	PostReportResponse publishForm(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId,
			@Valid @RequestBody PublishFormRequest request) {
		postReports.publishForm(user, negotiateId);
		return PostReportResponse.of(postReports.get(user, negotiateId));
	}

	@PostMapping("/negotiates/{negotiateId}/post-report/review")
	@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Nộp đánh giá về đối tác (UC33)", description = """
			Trả lời mọi câu hỏi của partnerForm. Chỉ nộp một lần và công khai trên portfolio hai bên; câu trả lời bị xóa \
			do vi phạm thì không phải trả lời lại.\s""" + COMPLETE_RULE + SIGNED_RULES
			+ """
			Riêng: ANSWER_REQUIRED, ANSWER_MISMATCH (400), PARTNER_FORM_MISSING, \
			PART_ALREADY_SUBMITTED (409).""")
	PostReportResponse submitReview(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId,
			@Valid @RequestBody SubmitReviewRequest request) {
		postReports.submitReview(user, negotiateId, request.toAnswers());
		return PostReportResponse.of(postReports.get(user, negotiateId));
	}

	@PostMapping("/negotiates/{negotiateId}/post-report/evidence-uploads")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Xin URL tải một ảnh minh chứng lên (UC33)", description = """
			Trả về URL hạn 10 phút. Client gửi file bằng PUT tới URL đó; tải xong mọi ảnh thì gọi POST \
			/negotiates/{negotiateId}/post-report/evidences.\s""" + SIGNED_RULES + """
			Riêng: INVALID_FILE (400, không phải JPG/PNG hoặc lớn hơn 5MB), \
			PART_ALREADY_SUBMITTED (409).""")
	EvidenceUploadResponse createEvidenceUpload(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody EvidenceUploadRequest request) {
		return EvidenceUploadResponse
				.of(evidences.createUpload(user, negotiateId, request.contentType(), request.size()));
	}

	@PostMapping("/negotiates/{negotiateId}/post-report/evidences")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Nộp minh chứng trả quyền lợi (UC33)", description = """
			Gửi tất cả ảnh đã tải lên trong một lần, từ 1 đến 20 ảnh; công khai trên portfolio hai bên và không sửa, nộp \
			thêm được, kể cả khi có ảnh bị xóa do vi phạm. Một ảnh không hợp lệ thì không ảnh \
			nào được lưu, và phải tải lại các ảnh.\s""" + COMPLETE_RULE + SIGNED_RULES + """
			Riêng: UPLOAD_NOT_FOUND, INVALID_FILE, DUPLICATE_UPLOAD (400), PART_ALREADY_SUBMITTED \
			(409).""")
	PostReportResponse submitEvidences(@AuthenticationPrincipal AuthenticatedUser user,
			@PathVariable long negotiateId, @Valid @RequestBody SubmitEvidencesRequest request) {
		evidences.submit(user, negotiateId, request.toEvidences());
		return PostReportResponse.of(postReports.get(user, negotiateId));
	}

}

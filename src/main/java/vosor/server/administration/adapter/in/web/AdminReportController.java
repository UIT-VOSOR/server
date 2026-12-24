package vosor.server.administration.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.administration.ReportStatus;
import vosor.server.administration.ReportTargetType;
import vosor.server.administration.application.ReportService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;

@RestController
@RequestMapping(ApiPaths.ADMIN_V1 + "/reports")
@Tag(name = "Xử lý báo cáo vi phạm", description = "Quản trị viên xử lý báo cáo của tổ chức (UC44)")
class AdminReportController {

	private final ReportService reports;

	AdminReportController(ReportService reports) {
		this.reports = reports;
	}

	@GetMapping
	@Operation(summary = "Danh sách báo cáo", description = """
			Mặc định báo cáo gửi trước xếp trước; hàng chờ xử lý là status=PENDING. Sắp xếp được theo id, createdAt, \
			handledAt. Mã lỗi: BAD_REQUEST (400).""")
	Page<ReportResponse> search(@RequestParam(required = false) @Nullable ReportStatus status,
			@RequestParam(required = false) @Nullable ReportTargetType targetType,
			@ParameterObject @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
		return reports.search(status, targetType, pageable).map(ReportResponse::of);
	}

	@GetMapping("/{reportId}")
	@Operation(summary = "Chi tiết báo cáo", description = "Mã lỗi: NOT_FOUND (404).")
	ReportResponse get(@PathVariable long reportId) {
		return ReportResponse.of(reports.get(reportId));
	}

	@PostMapping("/{reportId}/resolve")
	@Operation(summary = "Xử lý báo cáo", description = """
			Áp dụng biện pháp và chuyển báo cáo sang Đã xử lý trong cùng một giao dịch (BR02). Báo cáo portfolio: WARN \
			hoặc BLOCK. Báo cáo bài đăng: DELETE_POST kèm WARN; bài đã bị xóa từ trước thì chỉ WARN. Mã lỗi: \
			VALIDATION_FAILED, INVALID_REPORT_ACTIONS (400), NOT_FOUND (404), REPORT_ALREADY_HANDLED, \
			ALREADY_BLOCKED (409).""")
	ReportResponse resolve(@PathVariable long reportId, @AuthenticationPrincipal AuthenticatedUser admin,
			@Valid @RequestBody ResolveReportRequest request) {
		reports.resolve(reportId, admin.id(), request.toResolution());
		return get(reportId);
	}

	@PostMapping("/{reportId}/dismiss")
	@Operation(summary = "Bỏ qua báo cáo", description = """
			Mã lỗi: NOT_FOUND (404), REPORT_ALREADY_HANDLED (409).""")
	ReportResponse dismiss(@PathVariable long reportId, @AuthenticationPrincipal AuthenticatedUser admin,
			@RequestBody DismissReportRequest request) {
		reports.dismiss(reportId, admin.id(), request.note());
		return get(reportId);
	}

}

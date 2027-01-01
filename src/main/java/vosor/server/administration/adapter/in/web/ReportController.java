package vosor.server.administration.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.administration.application.ReportService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;

@RestController
@RequestMapping(ApiPaths.V1 + "/reports")
@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
@Tag(name = "Báo cáo vi phạm", description = "Tổ chức báo cáo vi phạm tới Quản trị viên (UC43)")
class ReportController {

	private final ReportService reports;

	ReportController(ReportService reports) {
		this.reports = reports;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Gửi báo cáo vi phạm", description = """
			Báo cáo portfolio của tổ chức khác, hoặc bài đăng mà người gọi xem được. Mỗi đối tượng chỉ có một báo cáo \
			chờ xử lý của cùng người gửi. Mã lỗi: VALIDATION_FAILED, CANNOT_REPORT_SELF (400), NOT_FOUND (404), \
			REPORT_PENDING (409).""")
	SubmittedReportResponse submit(@AuthenticationPrincipal AuthenticatedUser user,
			@Valid @RequestBody SubmitReportRequest request) {
		return SubmittedReportResponse.of(
				reports.submit(user, request.targetType(), request.targetId(), request.reason()));
	}

}

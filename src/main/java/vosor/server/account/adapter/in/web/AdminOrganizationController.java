package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.ManagedOrganizationService;
import vosor.server.account.application.OrganizationCriteria;
import vosor.server.account.application.SanctionService;
import vosor.server.common.AccountStatus;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.UserRole;

@RestController
@RequestMapping(ApiPaths.ADMIN_V1 + "/organizations")
@Tag(name = "Quản lý tổ chức", description = "Cảnh cáo, chặn (UC37) và thu hồi Verified (UC63)")
class AdminOrganizationController {

	private final ManagedOrganizationService organizations;

	private final SanctionService sanctions;

	AdminOrganizationController(ManagedOrganizationService organizations, SanctionService sanctions) {
		this.organizations = organizations;
		this.sanctions = sanctions;
	}

	@GetMapping
	@Operation(summary = "Danh sách tổ chức", description = """
			Chỉ gồm tổ chức đã xác thực email, mặc định mới đăng ký trước. Từ khóa tìm trong tên và email, không phân \
			biệt hoa thường và dấu. Sắp xếp được theo accountId, createdAt, email, name, status. Mã lỗi: \
			BAD_REQUEST (400).""")
	Page<ManagedOrganizationResponse> search(@RequestParam(required = false) @Nullable String keyword,
			@RequestParam(required = false) @Nullable UserRole organizationType,
			@RequestParam(required = false) @Nullable AccountStatus status,
			@RequestParam(required = false) @Nullable Boolean verified,
			@ParameterObject @PageableDefault(size = 20, sort = "createdAt",
					direction = Sort.Direction.DESC) Pageable pageable) {
		return organizations.search(new OrganizationCriteria(keyword, organizationType, status, verified), pageable)
				.map(ManagedOrganizationResponse::of);
	}

	@GetMapping("/{accountId}")
	@Operation(summary = "Chi tiết tổ chức", description = """
			Kèm lịch sử cảnh cáo và chặn. Mã lỗi: NOT_FOUND (404).""")
	ManagedOrganizationDetailsResponse get(@PathVariable long accountId) {
		return ManagedOrganizationDetailsResponse.of(organizations.get(accountId));
	}

	@PostMapping("/{accountId}/warnings")
	@Operation(summary = "Cảnh cáo tổ chức", description = """
			Hiển thị công khai trên portfolio, tự hết hiệu lực khi hết hạn. Tổ chức đang bị chặn vẫn giữ trạng thái bị \
			chặn. Mã lỗi: VALIDATION_FAILED (400), NOT_FOUND (404).""")
	ManagedOrganizationDetailsResponse warn(@PathVariable long accountId,
			@AuthenticationPrincipal AuthenticatedUser admin, @Valid @RequestBody WarningRequest request) {
		sanctions.warn(accountId, admin.id(), request.toNotice());
		return get(accountId);
	}

	@PostMapping("/{accountId}/warnings/{warningId}/remove")
	@Operation(summary = "Gỡ cảnh cáo", description = """
			Chỉ khi cảnh cáo đang hiệu lực và đã qua 7 ngày (BR34). Mã lỗi: NOT_FOUND (404), \
			WARNING_NOT_REMOVABLE (409).""")
	ManagedOrganizationDetailsResponse removeWarning(@PathVariable long accountId, @PathVariable long warningId,
			@AuthenticationPrincipal AuthenticatedUser admin) {
		sanctions.removeWarning(accountId, warningId, admin.id());
		return get(accountId);
	}

	@PostMapping("/{accountId}/block")
	@Operation(summary = "Chặn tổ chức", description = """
			Tổ chức chỉ còn quyền như Khách, bài đăng bị ẩn và không nhận Apply/Interest (BR03). Mã lỗi: \
			VALIDATION_FAILED (400), NOT_FOUND (404), ALREADY_BLOCKED (409).""")
	ManagedOrganizationDetailsResponse block(@PathVariable long accountId,
			@AuthenticationPrincipal AuthenticatedUser admin, @Valid @RequestBody BlockRequest request) {
		sanctions.block(accountId, admin.id(), request.reason(), null);
		return get(accountId);
	}

	@PostMapping("/{accountId}/unblock")
	@Operation(summary = "Bỏ chặn tổ chức", description = """
			Trạng thái về WARNED nếu còn cảnh cáo hiệu lực, ngược lại NORMAL. Mã lỗi: NOT_FOUND (404), \
			NOT_BLOCKED (409).""")
	ManagedOrganizationDetailsResponse unblock(@PathVariable long accountId,
			@AuthenticationPrincipal AuthenticatedUser admin) {
		sanctions.unblock(accountId, admin.id());
		return get(accountId);
	}

	@PostMapping("/{accountId}/revoke-verification")
	@Operation(summary = "Thu hồi Verified", description = """
			Bắt buộc kèm cảnh cáo. Yêu cầu Apply/Interest đã gửi vẫn hiệu lực; tổ chức không còn xem được bài Chỉ \
			Verified (BR36). Mã lỗi: VALIDATION_FAILED (400), NOT_FOUND (404), NOT_VERIFIED (409).""")
	ManagedOrganizationDetailsResponse revokeVerification(@PathVariable long accountId,
			@AuthenticationPrincipal AuthenticatedUser admin, @Valid @RequestBody WarningRequest request) {
		sanctions.revokeVerified(accountId, admin.id(), request.toNotice());
		return get(accountId);
	}

}

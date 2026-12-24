package vosor.server.portfolio.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import vosor.server.portfolio.application.PackageService;

@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Package", description = "Gói tài trợ của Sponsor: xem, tạo, sửa, đóng/mở, xóa")
class PackageController {

	private final PackageService packages;

	PackageController(PackageService packages) {
		this.packages = packages;
	}

	@GetMapping("/organizations/{accountId}/packages")
	@SecurityRequirements
	@Operation(summary = "Package của một tổ chức", description = """
			Mới nhất trước, gồm cả mục đã Closed (UC06). Không cần đăng nhập. Tổ chức không phải Sponsor thì danh sách \
			rỗng. Mã lỗi: INVALID_CURSOR (400), NOT_FOUND (404, không tồn tại hoặc chưa xác thực email).""")
	CursorPage<PackageDetailsResponse> list(@PathVariable long accountId, CursorPageRequest page) {
		return packages.list(accountId, page).map(PackageDetailsResponse::of);
	}

	@GetMapping("/packages/{packageId}")
	@SecurityRequirements
	@Operation(summary = "Xem một Package", description = "Không cần đăng nhập. Mã lỗi: NOT_FOUND (404).")
	PackageDetailsResponse get(@PathVariable long packageId) {
		return PackageDetailsResponse.of(packages.get(packageId));
	}

	@PostMapping("/packages")
	@PreAuthorize("hasRole('SPONSOR')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Tạo Package", description = """
			Package mới ở trạng thái Open và không tự hiển thị trên Marketplace (UC15). Mã lỗi: VALIDATION_FAILED, \
			PACKAGE_VALUE_REQUIRED, PACKAGE_VALUE_MISMATCH, CUSTOM_FIELD_LABEL_REQUIRED, FIELD_NOT_FOUND (400).""")
	PackageDetailsResponse create(@AuthenticationPrincipal AuthenticatedUser user,
			@Valid @RequestBody PackageRequest request) {
		return PackageDetailsResponse.of(packages.create(user, request.toContent()));
	}

	@PutMapping("/packages/{packageId}")
	@PreAuthorize("hasRole('SPONSOR')")
	@Operation(summary = "Sửa Package", description = """
			Chủ sở hữu thay toàn bộ nội dung, trạng thái giữ nguyên (UC16). Mã lỗi: như khi tạo, thêm PACKAGE_ITEM_NOT_FOUND (400), FORBIDDEN \
			(403), NOT_FOUND (404).""")
	PackageDetailsResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long packageId,
			@Valid @RequestBody PackageRequest request) {
		return PackageDetailsResponse.of(packages.update(user, packageId, request.toContent()));
	}

	@PutMapping("/packages/{packageId}/status")
	@PreAuthorize("hasRole('SPONSOR')")
	@Operation(summary = "Mở hoặc đóng Package", description = """
			Không đóng được khi đang gắn với phiên Present Pending, Đang diễn ra hoặc Negotiate Pending (UC52, BR22). \
			Gửi trạng thái hiện tại thì không đổi gì. Mã lỗi: VALIDATION_FAILED (400), FORBIDDEN (403), NOT_FOUND \
			(404), ATTACHMENT_IN_USE (409).""")
	PackageDetailsResponse changeStatus(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long packageId,
			@Valid @RequestBody ChangeOpenStatusRequest request) {
		return PackageDetailsResponse.of(packages.changeStatus(user, packageId, request.status()));
	}

	@DeleteMapping("/packages/{packageId}")
	@PreAuthorize("hasRole('SPONSOR')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Xóa Package", description = """
			Chỉ xóa được Package chưa từng được đính kèm (UC17, BR31). Mã lỗi: FORBIDDEN (403), NOT_FOUND (404), \
			ALREADY_ATTACHED (409).""")
	void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long packageId) {
		packages.delete(user, packageId);
	}

}

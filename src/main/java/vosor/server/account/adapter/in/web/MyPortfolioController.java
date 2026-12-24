package vosor.server.account.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.OrganizationContact;
import vosor.server.account.application.PortfolioService;
import vosor.server.account.application.SponsorDetails;
import vosor.server.account.application.VolunteerDetails;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;

/** Mọi thao tác chỉ tác động lên portfolio của người gọi, nên không cần kiểm tra quyền sở hữu riêng. */
@RestController
@RequestMapping(ApiPaths.V1 + "/me/portfolio")
@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
@Tag(name = "Portfolio của tôi", description = "Tổ chức xem và cập nhật portfolio của mình (UC04)")
class MyPortfolioController {

	private final PortfolioService portfolios;

	MyPortfolioController(PortfolioService portfolios) {
		this.portfolios = portfolios;
	}

	@GetMapping
	@Operation(summary = "Portfolio của tôi", description = "Cùng nội dung với portfolio công khai.")
	PortfolioResponse get(@AuthenticationPrincipal AuthenticatedUser user) {
		return PortfolioResponse.of(portfolios.get(user.id()));
	}

	@PutMapping("/volunteer")
	@PreAuthorize("hasRole('VOLUNTEER')")
	@Operation(summary = "Cập nhật portfolio Volunteer", description = """
			Thay toàn bộ thông tin, trừ logo; tick xanh giữ nguyên. Mã lỗi: VALIDATION_FAILED, FIELD_NOT_FOUND (400).""")
	PortfolioResponse updateVolunteer(@AuthenticationPrincipal AuthenticatedUser user,
			@Valid @RequestBody UpdateVolunteerPortfolioRequest request) {
		portfolios.updateVolunteer(user.id(), request.name(),
				new OrganizationContact(request.contactPhone(), request.contactEmail(), request.description()),
				new VolunteerDetails(request.foundedYear(), request.university(), request.faculty()),
				request.fieldIds());
		return get(user);
	}

	@PutMapping("/sponsor")
	@PreAuthorize("hasRole('SPONSOR')")
	@Operation(summary = "Cập nhật portfolio Sponsor", description = """
			Thay toàn bộ thông tin, trừ logo; tick xanh giữ nguyên. Mã lỗi: VALIDATION_FAILED, FIELD_NOT_FOUND (400), \
			TAX_CODE_TAKEN (409).""")
	PortfolioResponse updateSponsor(@AuthenticationPrincipal AuthenticatedUser user,
			@Valid @RequestBody UpdateSponsorPortfolioRequest request) {
		portfolios.updateSponsor(user.id(), request.name(),
				new OrganizationContact(request.contactPhone(), request.contactEmail(), request.description()),
				new SponsorDetails(request.taxCode(), request.address()), request.fieldIds());
		return get(user);
	}

	@PostMapping("/logo-uploads")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Xin URL tải logo lên", description = """
			Trả về URL hạn 10 phút. Client gửi file bằng PUT tới URL đó, rồi gọi PUT /me/portfolio/logo. Mã lỗi: \
			INVALID_FILE (400, không phải JPG/PNG hoặc lớn hơn 5MB).""")
	LogoUploadResponse createLogoUpload(@AuthenticationPrincipal AuthenticatedUser user,
			@Valid @RequestBody LogoUploadRequest request) {
		return LogoUploadResponse.of(portfolios.createLogoUpload(user.id(), request.contentType(), request.size()));
	}

	@PutMapping("/logo")
	@Operation(summary = "Đổi logo", description = """
			Kiểm tra file đã tải lên và dùng làm logo. Mã lỗi: UPLOAD_NOT_FOUND, INVALID_FILE (400).""")
	PortfolioResponse changeLogo(@AuthenticationPrincipal AuthenticatedUser user,
			@Valid @RequestBody ChangeLogoRequest request) {
		portfolios.changeLogo(user.id(), request.uploadKey());
		return get(user);
	}

	@DeleteMapping("/logo")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Gỡ logo", description = "Không có logo thì vẫn trả về 204.")
	void removeLogo(@AuthenticationPrincipal AuthenticatedUser user) {
		portfolios.removeLogo(user.id());
	}

}

package vosor.server.account.adapter.in.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.account.application.PortfolioService;
import vosor.server.common.ApiPaths;

/**
 * Portfolio công khai, Khách cũng xem được (BR15). Chỉ gồm dữ liệu của module này; Proposal/Package (#28, #31), lịch sử
 * hợp tác và Post-report (Phase 3) do module sở hữu cung cấp ở endpoint riêng, vì account không gọi module nghiệp vụ.
 */
@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Portfolio tổ chức", description = "Portfolio công khai và danh mục lĩnh vực")
class OrganizationController {

	private final PortfolioService portfolios;

	OrganizationController(PortfolioService portfolios) {
		this.portfolios = portfolios;
	}

	@GetMapping("/organizations/{accountId}")
	@SecurityRequirements
	@Operation(summary = "Xem portfolio tổ chức", description = """
			Thông tin cơ bản, tick xanh, trạng thái tài khoản và lịch sử cảnh cáo (UC06). Không cần đăng nhập. Mã lỗi: \
			NOT_FOUND (404, không tồn tại hoặc tài khoản chưa xác thực email).""")
	PortfolioResponse get(@PathVariable long accountId) {
		return PortfolioResponse.of(portfolios.get(accountId));
	}

	@GetMapping("/fields")
	@SecurityRequirements
	@Operation(summary = "Danh mục lĩnh vực", description = "Mọi lĩnh vực để chọn (BR04), xếp theo tên.")
	List<FieldResponse> fields() {
		return portfolios.listFields().stream().map(FieldResponse::of).toList();
	}

}

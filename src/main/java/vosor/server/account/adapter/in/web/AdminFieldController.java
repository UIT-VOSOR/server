package vosor.server.account.adapter.in.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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

import vosor.server.account.application.FieldManagementService;
import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;

@RestController
@RequestMapping(ApiPaths.ADMIN_V1 + "/fields")
@Tag(name = "Danh mục lĩnh vực", description = "Quản trị viên thêm, sửa, xóa lĩnh vực (UC64, BR04)")
class AdminFieldController {

	private final FieldManagementService fields;

	AdminFieldController(FieldManagementService fields) {
		this.fields = fields;
	}

	@GetMapping
	@Operation(summary = "Danh sách lĩnh vực", description = """
			Mọi lĩnh vực, xếp theo tên, kèm số tổ chức, Proposal, Package đang dùng.""")
	List<ManagedFieldResponse> list() {
		return fields.list().stream().map(ManagedFieldResponse::of).toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Thêm lĩnh vực", description = """
			Mã lỗi: VALIDATION_FAILED (400), FIELD_NAME_TAKEN (409).""")
	FieldResponse create(@AuthenticationPrincipal AuthenticatedUser admin, @Valid @RequestBody FieldRequest request) {
		return FieldResponse.of(fields.create(request.name(), request.description(), admin.id()));
	}

	@PutMapping("/{fieldId}")
	@Operation(summary = "Sửa lĩnh vực", description = """
			Mã lỗi: VALIDATION_FAILED (400), NOT_FOUND (404), FIELD_NAME_TAKEN (409).""")
	FieldResponse update(@PathVariable long fieldId, @AuthenticationPrincipal AuthenticatedUser admin,
			@Valid @RequestBody FieldRequest request) {
		return FieldResponse.of(fields.update(fieldId, request.name(), request.description(), admin.id()));
	}

	@DeleteMapping("/{fieldId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Xóa lĩnh vực", description = """
			Chỉ xóa được lĩnh vực chưa được tổ chức, Proposal hay Package nào dùng. Mã lỗi: NOT_FOUND (404), \
			FIELD_IN_USE (409).""")
	void delete(@PathVariable long fieldId, @AuthenticationPrincipal AuthenticatedUser admin) {
		fields.delete(fieldId, admin.id());
	}

}

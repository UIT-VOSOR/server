package vosor.server.marketplace.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.Visibility;
import vosor.server.marketplace.application.ManagedPostCriteria;
import vosor.server.marketplace.application.PostModerationService;

@RestController
@RequestMapping(ApiPaths.ADMIN_V1 + "/posts")
@Tag(name = "Quản lý bài đăng", description = "Quản trị viên rà soát và xóa bài đăng vi phạm (UC38)")
class AdminPostController {

	private final PostModerationService moderation;

	AdminPostController(PostModerationService moderation) {
		this.moderation = moderation;
	}

	@GetMapping
	@Operation(summary = "Danh sách bài đăng để rà soát", description = """
			Mọi bài chưa xóa, kể cả bài Chỉ mình tôi và bài của tổ chức đang bị chặn; mặc định mới nhất trước. Từ khóa \
			tìm trong caption, không phân biệt hoa thường và dấu. Sắp xếp được theo id, createdAt, updatedAt. Mã lỗi: \
			BAD_REQUEST (400).""")
	Page<PostResponse> search(@RequestParam(required = false) @Nullable String keyword,
			@RequestParam(required = false) @Nullable Long authorAccountId,
			@RequestParam(required = false) @Nullable Visibility visibility,
			@ParameterObject @PageableDefault(size = 20, sort = "createdAt",
					direction = Sort.Direction.DESC) Pageable pageable) {
		return moderation.search(new ManagedPostCriteria(keyword, authorAccountId, visibility), pageable)
				.map(PostResponse::of);
	}

	@GetMapping("/{postId}")
	@Operation(summary = "Xem một bài đăng", description = "Mã lỗi: NOT_FOUND (404, không tồn tại hoặc đã xóa).")
	PostResponse get(@PathVariable long postId) {
		return PostResponse.of(moderation.get(postId));
	}

	@PostMapping("/{postId}/delete")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Xóa bài đăng vi phạm", description = """
			Bắt buộc kèm cảnh cáo chủ bài (BR01); yêu cầu đã gửi qua bài vẫn còn. Mã lỗi: VALIDATION_FAILED (400), \
			NOT_FOUND (404).""")
	void delete(@PathVariable long postId, @AuthenticationPrincipal AuthenticatedUser admin,
			@Valid @RequestBody DeletePostRequest request) {
		moderation.deleteViolating(postId, admin.id(), request.toNotice());
	}

}

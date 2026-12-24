package vosor.server.marketplace.adapter.in.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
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
import vosor.server.common.Viewer;
import vosor.server.marketplace.application.PostService;

@RestController
@RequestMapping(ApiPaths.V1 + "/posts")
@Tag(name = "Bài đăng", description = "Marketplace: xem, tìm kiếm, tạo, sửa, xóa bài đăng")
class PostController {

	private final PostService posts;

	PostController(PostService posts) {
		this.posts = posts;
	}

	@GetMapping
	@SecurityRequirements
	@Operation(summary = "Xem, tìm kiếm và lọc bài đăng", description = """
			Mới nhất trước, chỉ gồm bài người gọi được xem (UC07, UC08). Khách và tài khoản bị chặn chỉ thấy bài Công \
			khai. Bài của tổ chức đang bị chặn không hiển thị. Các tiêu chí kết hợp bằng "và". Mã lỗi: \
			VALIDATION_FAILED, INVALID_CURSOR (400).""")
	CursorPage<PostResponse> search(Viewer viewer, @Valid @ParameterObject PostSearchParams params,
			CursorPageRequest page) {
		return posts.search(viewer, params.toCriteria(), page).map(PostResponse::of);
	}

	@GetMapping("/{postId}")
	@SecurityRequirements
	@Operation(summary = "Xem một bài đăng", description = """
			Mã lỗi: NOT_FOUND (404, không tồn tại, đã xóa hoặc không có quyền xem).""")
	PostResponse get(Viewer viewer, @PathVariable long postId) {
		return PostResponse.of(posts.get(viewer, postId));
	}

	@PostMapping
	@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Tạo bài đăng", description = """
			Volunteer đính kèm đúng một Proposal, Sponsor ít nhất một Package, đều đang Open (UC51, BR21). Mã lỗi: \
			VALIDATION_FAILED, INVALID_ATTACHMENT, ATTACHMENT_NOT_FOUND (400), ATTACHMENT_NOT_OPEN (409).""")
	PostResponse publish(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody PostRequest request) {
		return PostResponse.of(posts.publish(user, request.toContent()));
	}

	@PutMapping("/{postId}")
	@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
	@Operation(summary = "Sửa bài đăng", description = """
			Chủ bài thay caption, quyền xem và phần đính kèm (UC57). Phần đính kèm giữ nguyên không cần còn Open, phần \
			thêm mới phải Open. Yêu cầu đã gửi qua bài không đổi. Mã lỗi: như khi tạo, thêm FORBIDDEN (403), \
			NOT_FOUND (404).""")
	PostResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long postId,
			@Valid @RequestBody PostRequest request) {
		return PostResponse.of(posts.update(user, postId, request.toContent()));
	}

	@DeleteMapping("/{postId}")
	@PreAuthorize("hasAnyRole('VOLUNTEER', 'SPONSOR')")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Xóa bài đăng", description = """
			Chủ bài xóa bài; yêu cầu đã gửi qua bài vẫn còn (UC58). Mã lỗi: FORBIDDEN (403), NOT_FOUND (404).""")
	void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long postId) {
		posts.delete(user, postId);
	}

}

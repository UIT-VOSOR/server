package vosor.server.common.web;

import java.net.URI;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.RateLimitExceededException;

/**
 * Chuyển mọi lỗi của API thành {@link ProblemDetail} (RFC 9457) với định dạng thống nhất:
 *
 * <pre>
 * {
 *   "type": "about:blank", "title": "Bad Request", "status": 400,
 *   "detail": "Dữ liệu không hợp lệ", "instance": "/api/v1/...",
 *   "code": "VALIDATION_FAILED",
 *   "errors": [ { "field": "name", "message": "must not be blank" } ]
 * }
 * </pre>
 *
 * <p>Các lỗi chuẩn của Spring MVC (sai phương thức, thiếu tham số, 404 đường dẫn...) được lớp cha xử lý và cũng trả
 * về {@code ProblemDetail}.
 */
@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();

	@ExceptionHandler(BusinessException.class)
	ProblemDetail handleBusiness(BusinessException ex, HttpServletRequest request) {
		return withInstance(problem(ex.getStatus(), ex.getMessage(), ex.getCode()), request);
	}

	@ExceptionHandler(RateLimitExceededException.class)
	ResponseEntity<ProblemDetail> handleRateLimit(RateLimitExceededException ex, HttpServletRequest request) {
		return ResponseEntity.status(ex.getStatus())
				.header(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds()))
				.body(handleBusiness(ex, request));
	}

	/** Ràng buộc {@code @Validated} ở tầng service. */
	@ExceptionHandler(ConstraintViolationException.class)
	ProblemDetail handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
		List<FieldErrorItem> errors = ex.getConstraintViolations().stream()
				.map(v -> new FieldErrorItem(lastNode(v.getPropertyPath().toString()), v.getMessage()))
				.toList();
		return withInstance(validationProblem(errors), request);
	}

	/** Tham số {@code sort} trỏ tới thuộc tính không tồn tại. */
	@ExceptionHandler(PropertyReferenceException.class)
	ProblemDetail handlePropertyReference(PropertyReferenceException ex, HttpServletRequest request) {
		return withInstance(problem(HttpStatus.BAD_REQUEST,
				"Không thể sắp xếp theo thuộc tính '%s'".formatted(ex.getPropertyName()), ApiErrorCodes.BAD_REQUEST),
				request);
	}

	/**
	 * Lỗi phân quyền ném ra từ controller/service (method security). Người dùng chưa đăng nhập nhận 401, đã đăng nhập
	 * nhận 403 (tài khoản bị chặn có mã riêng). Lỗi ở tầng filter do {@code ProblemDetailSecurityHandler} chuyển về đây.
	 */
	@ExceptionHandler(AccessDeniedException.class)
	ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (trustResolver.isAnonymous(authentication)) {
			return withInstance(unauthorized(), request);
		}
		if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user
				&& user.isBlocked()) {
			// MSG 11
			return withInstance(problem(HttpStatus.FORBIDDEN,
					"Tài khoản của bạn đang bị chặn. Bạn chỉ có quyền xem như Khách.",
					ApiErrorCodes.ACCOUNT_BLOCKED), request);
		}
		return withInstance(problem(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này",
				ApiErrorCodes.FORBIDDEN), request);
	}

	@ExceptionHandler(AuthenticationException.class)
	ProblemDetail handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
		return withInstance(unauthorized(), request);
	}

	/** Lỗi không lường trước: ghi log đầy đủ, không lộ chi tiết nội bộ cho client. */
	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
		log.error("Lỗi không xử lý được: {} {}", request.getMethod(), request.getRequestURI(), ex);
		return withInstance(problem(HttpStatus.INTERNAL_SERVER_ERROR, "Đã có lỗi xảy ra, vui lòng thử lại sau",
				ApiErrorCodes.INTERNAL_ERROR), request);
	}

	/** Body JSON không qua được {@code @Valid}. */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldErrorItem> errors = ex.getBindingResult().getAllErrors().stream()
				.map(error -> new FieldErrorItem(
						error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName(),
						error.getDefaultMessage()))
				.toList();
		return ResponseEntity.badRequest().headers(headers).body(withInstance(validationProblem(errors), request));
	}

	/** Tham số path/query (hoặc body) không qua được ràng buộc khai báo trên tham số của controller. */
	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldErrorItem> errors = ex.getParameterValidationResults().stream()
				.flatMap(result -> result.getResolvableErrors().stream()
						.map(error -> new FieldErrorItem(fieldName(result.getMethodParameter().getParameterName(), error),
								error.getDefaultMessage())))
				.toList();
		return ResponseEntity.badRequest().headers(headers).body(withInstance(validationProblem(errors), request));
	}

	/** Bổ sung {@code code} và {@code instance} cho các lỗi chuẩn của Spring MVC để client luôn có trường này. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
		if (response != null && response.getBody() instanceof ProblemDetail problem
				&& (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
			HttpStatus resolved = HttpStatus.resolve(statusCode.value());
			problem.setProperty("code", resolved != null ? resolved.name() : ApiErrorCodes.BAD_REQUEST);
		}
		if (response != null && response.getBody() instanceof ProblemDetail problem) {
			withInstance(problem, request);
		}
		return response;
	}

	private static ProblemDetail validationProblem(List<FieldErrorItem> errors) {
		ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", ApiErrorCodes.VALIDATION_FAILED);
		problem.setProperty("errors", errors);
		return problem;
	}

	private static ProblemDetail withInstance(ProblemDetail problem, HttpServletRequest request) {
		if (problem.getInstance() == null) {
			problem.setInstance(URI.create(request.getRequestURI()));
		}
		return problem;
	}

	private static ProblemDetail withInstance(ProblemDetail problem, WebRequest request) {
		if (request instanceof ServletWebRequest servletRequest) {
			withInstance(problem, servletRequest.getRequest());
		}
		return problem;
	}

	private static ProblemDetail unauthorized() {
		return problem(HttpStatus.UNAUTHORIZED, "Bạn cần đăng nhập để thực hiện thao tác này",
				ApiErrorCodes.UNAUTHORIZED);
	}

	static ProblemDetail problem(HttpStatus status, String detail, String code) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty("code", code);
		return problem;
	}

	private static String fieldName(@Nullable String parameterName, MessageSourceResolvable error) {
		if (error instanceof FieldError fieldError) {
			return fieldError.getField();
		}
		return parameterName != null ? parameterName : "";
	}

	private static String lastNode(String propertyPath) {
		int dot = propertyPath.lastIndexOf('.');
		return dot >= 0 ? propertyPath.substring(dot + 1) : propertyPath;
	}

	/** Một lỗi kiểm tra dữ liệu: tên trường và thông báo. */
	record FieldErrorItem(String field, @Nullable String message) {
	}

}

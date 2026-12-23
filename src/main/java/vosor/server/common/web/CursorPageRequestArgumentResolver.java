package vosor.server.common.web;

import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import vosor.server.common.BusinessException;
import vosor.server.common.Cursor;
import vosor.server.common.CursorPageRequest;

/**
 * Đọc {@link CursorPageRequest} từ query {@code cursor} và {@code size}.
 *
 * <p>Giống {@code Pageable}: thiếu {@code size} hoặc {@code size < 1} thì dùng mặc định, lớn hơn tối đa thì lấy tối
 * đa. {@code size} không phải số hoặc {@code cursor} sai trả 400.
 */
class CursorPageRequestArgumentResolver implements HandlerMethodArgumentResolver {

	static final String CURSOR_PARAM = "cursor";

	static final String SIZE_PARAM = "size";

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return CursorPageRequest.class.equals(parameter.getParameterType());
	}

	@Override
	public CursorPageRequest resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
			NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) {
		String cursor = webRequest.getParameter(CURSOR_PARAM);
		Cursor after = StringUtils.hasText(cursor) ? Cursor.decode(cursor) : null;
		return new CursorPageRequest(after, size(webRequest.getParameter(SIZE_PARAM)));
	}

	private static int size(@Nullable String value) {
		if (!StringUtils.hasText(value)) {
			return CursorPageRequest.DEFAULT_SIZE;
		}
		int size;
		try {
			size = Integer.parseInt(value.trim());
		}
		catch (NumberFormatException ex) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, ApiErrorCodes.BAD_REQUEST,
					"Tham số size phải là số nguyên");
		}
		if (size < 1) {
			return CursorPageRequest.DEFAULT_SIZE;
		}
		return Math.min(size, CursorPageRequest.MAX_SIZE);
	}

}

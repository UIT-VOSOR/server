package vosor.server.common;

import org.springframework.http.HttpStatus;

/**
 * Lỗi nghiệp vụ có chủ đích, được trả về client dưới dạng {@code ProblemDetail}.
 *
 * <p>{@code code} là mã lỗi ổn định cho client xử lý (ví dụ {@code PROPOSAL_NOT_FOUND}); {@code message} là
 * mô tả cho người dùng và được đưa vào trường {@code detail}.
 */
public class BusinessException extends RuntimeException {

	private final HttpStatus status;

	private final String code;

	public BusinessException(HttpStatus status, String code, String message) {
		super(message);
		this.status = status;
		this.code = code;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

}

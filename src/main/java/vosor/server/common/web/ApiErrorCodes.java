package vosor.server.common.web;

/**
 * Mã lỗi chung trong trường {@code code} của {@code ProblemDetail}.
 */
final class ApiErrorCodes {

	static final String VALIDATION_FAILED = "VALIDATION_FAILED";

	static final String BAD_REQUEST = "BAD_REQUEST";

	static final String UNAUTHORIZED = "UNAUTHORIZED";

	static final String FORBIDDEN = "FORBIDDEN";

	static final String ACCOUNT_BLOCKED = "ACCOUNT_BLOCKED";

	static final String ORIGIN_NOT_ALLOWED = "ORIGIN_NOT_ALLOWED";

	static final String INTERNAL_ERROR = "INTERNAL_ERROR";

	private ApiErrorCodes() {
	}

}

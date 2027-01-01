package vosor.server.administration.application;

/** Loại thông báo, khớp enum {@code notification_type} trong CSDL. Phase 1 chỉ tạo một phần các loại này. */
public enum NotificationType {

	NEW_REQUEST,

	NEGOTIATE_MATCHED,

	PARTNER_DECISION,

	NEGOTIATE_UPDATE,

	NEW_MESSAGE,

	NEW_COMMENT,

	COMMENT_REPORTED,

	PRESENT_ENDED,

	PRESENT_CANCELLED,

	POST_REPORT_OPENED,

	POST_REPORT_RESUBMIT,

	VERIFICATION_RESULT,

	VERIFICATION_REVOKED,

	WARNING,

	BLOCK,

	REPORT_RESULT

}

package vosor.server.negotiate;

/** Trạng thái Negotiate; các chuyển trạng thái hợp lệ theo {@code negotiate-state.md}. */
public enum NegotiateStatus {

	PENDING,

	SIGNED,

	CANCEL,

	COMPLETE

}

package vosor.server.negotiate;

/** Lựa chọn của một bên trong Negotiate, đổi được khi còn {@code PENDING} (BR28). */
public enum NegotiateDecision {

	CANCEL,

	/** Chưa quyết định. */
	NONE,

	SIGN

}

package vosor.server.negotiate;

/** Trạng thái Negotiate; các chuyển trạng thái hợp lệ theo {@code negotiate-state.md}. */
public enum NegotiateStatus {

	PENDING,

	SIGNED,

	CANCEL,

	COMPLETE;

	/** Hội thoại của Negotiate đã {@code CANCEL} hoặc {@code COMPLETE} chỉ còn đọc được (quyết định D-21). */
	public boolean acceptsMessages() {
		return this == PENDING || this == SIGNED;
	}

}

package vosor.server.negotiate;

/** Trạng thái Negotiate; các chuyển trạng thái hợp lệ theo {@code negotiate-state.md}. */
public enum NegotiateStatus {

	PENDING,

	SIGNED,

	CANCEL,

	COMPLETE;

	public boolean canBecome(NegotiateStatus next) {
		return switch (this) {
			case PENDING -> next == SIGNED || next == CANCEL;
			case SIGNED -> next == COMPLETE;
			case CANCEL, COMPLETE -> false;
		};
	}

	/** Chưa kết thúc. Sau đó hội thoại chỉ còn đọc được (quyết định D-21), nội dung Negotiate không sửa được. */
	public boolean isActive() {
		return this == PENDING || this == SIGNED;
	}

}

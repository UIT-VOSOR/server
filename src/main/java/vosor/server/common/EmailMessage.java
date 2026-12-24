package vosor.server.common;

/** Các email hệ thống gửi đi; nội dung theo SRS. {@code toString()} không chứa token hay địa chỉ email. */
public sealed interface EmailMessage {

	/** Địa chỉ người nhận. */
	String to();

	/**
	 * Link xác thực email đăng ký, hiệu lực 15 phút (UC01-BR3).
	 *
	 * @param token giá trị gốc của token dùng một lần
	 */
	record EmailVerification(String to, String token) implements EmailMessage {

		@Override
		public String toString() {
			return "EmailVerification";
		}

	}

	/**
	 * Link đặt lại mật khẩu, hiệu lực 30 phút (UC03-BR2).
	 *
	 * @param token giá trị gốc của token dùng một lần
	 */
	record PasswordReset(String to, String token) implements EmailMessage {

		@Override
		public String toString() {
			return "PasswordReset";
		}

	}

	/**
	 * Báo cho đối tác của Negotiate khi một tổ chức bị chặn (UC37-BR6, BR03).
	 *
	 * @param partnerName tên người nhận
	 * @param blockedName tên tổ chức bị chặn
	 * @param proposalName tên Proposal của Negotiate
	 * @param reason lý do chặn
	 */
	record PartnerBlocked(String to, String partnerName, String blockedName, String proposalName, String reason,
			NegotiateOutcome outcome) implements EmailMessage {

		@Override
		public String toString() {
			return "PartnerBlocked";
		}

	}

	/** Trạng thái Negotiate chuyển sang khi một bên bị chặn. */
	enum NegotiateOutcome {

		CANCEL, COMPLETE

	}

}

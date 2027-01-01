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
	 * Ghép đôi thành công, gửi riêng cho từng bên (UC19-BR6, BR39).
	 *
	 * @param recipientName tên tổ chức nhận email
	 * @param partnerName tên đối tác
	 */
	record MatchSucceeded(String to, String recipientName, String partnerName, String proposalName)
			implements EmailMessage {

		@Override
		public String toString() {
			return "MatchSucceeded";
		}

	}

	/** Yêu cầu xác minh được chấp nhận (UC39-BR5, BR39). */
	record VerificationAccepted(String to, String organizationName) implements EmailMessage {

		@Override
		public String toString() {
			return "VerificationAccepted";
		}

	}

	/** Yêu cầu xác minh bị từ chối (UC39-BR5, BR39). */
	record VerificationDenied(String to, String organizationName, String reason) implements EmailMessage {

		@Override
		public String toString() {
			return "VerificationDenied";
		}

	}

}

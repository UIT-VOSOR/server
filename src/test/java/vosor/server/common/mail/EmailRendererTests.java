package vosor.server.common.mail;

import java.net.URI;

import org.junit.jupiter.api.Test;

import vosor.server.common.EmailMessage;
import vosor.server.common.EmailMessage.EmailVerification;
import vosor.server.common.EmailMessage.MatchSucceeded;
import vosor.server.common.EmailMessage.PasswordReset;
import vosor.server.common.EmailMessage.VerificationAccepted;
import vosor.server.common.EmailMessage.VerificationDenied;
import vosor.server.common.mail.MailProperties.Delivery;

import static org.assertj.core.api.Assertions.assertThat;

class EmailRendererTests {

	final EmailRenderer renderer = new EmailRenderer(
			new MailProperties(Delivery.FILE, "noreply@example.com", URI.create("https://web.test"), null));

	@Test
	void verificationFollowsSrs() {
		RenderedEmail email = renderer.render(new EmailVerification("a@example.com", "tok-1_x"));

		assertThat(email.subject()).isEqualTo("[VOSOR] Xác thực email đăng ký tài khoản");
		assertThat(email.text()).isEqualTo("""
				Xin chào, cảm ơn bạn đã đăng ký tài khoản VOSOR.

				Vui lòng nhấn vào link sau để xác thực email:

				https://web.test/verify-email?token=tok-1_x

				Link có hiệu lực trong 15 phút và chỉ dùng được một lần.

				Nếu bạn không thực hiện đăng ký, vui lòng bỏ qua email này.

				Trân trọng,
				Đội ngũ VOSOR
				""");
		assertThat(email.html()).contains("href=\"https://web.test/verify-email?token=tok-1_x\"")
				.contains("cảm ơn bạn đã đăng ký");
	}

	@Test
	void passwordResetFollowsSrs() {
		RenderedEmail email = renderer.render(new PasswordReset("a@example.com", "a b&c"));

		assertThat(email.subject()).isEqualTo("[VOSOR] Đặt lại mật khẩu");
		assertThat(email.text()).contains("https://web.test/reset-password?token=a%20b%26c", "30 phút");
	}

	@Test
	void matchFollowsSrs() {
		RenderedEmail email = renderer.render(
				new MatchSucceeded("a@example.com", "CLB Áo Xanh", "Công ty Mặt Trời", "Mùa hè xanh"));

		assertThat(email.subject()).isEqualTo("[VOSOR] Ghép đôi thành công: Negotiate cho Mùa hè xanh đã được mở");
		assertThat(email.text()).isEqualTo("""
				Xin chào CLB Áo Xanh, bạn đã ghép đôi thành công với Công ty Mặt Trời cho Proposal Mùa hè xanh.

				Vui lòng đăng nhập VOSOR để bắt đầu Negotiate.

				Trân trọng,
				Đội ngũ VOSOR
				""");
	}

	@Test
	void verificationResultFollowsSrs() {
		RenderedEmail accepted = renderer.render(new VerificationAccepted("a@example.com", "CLB Áo Xanh"));
		assertThat(accepted.subject()).isEqualTo("[VOSOR] Yêu cầu xác minh của bạn đã được chấp nhận");
		assertThat(accepted.text()).contains("Xin chào CLB Áo Xanh,", "Portfolio của bạn đã được gắn tick xanh.");

		RenderedEmail denied = renderer
				.render(new VerificationDenied("a@example.com", "CLB Áo Xanh", "Thiếu giấy tờ"));
		assertThat(denied.subject()).isEqualTo("[VOSOR] Yêu cầu xác minh của bạn đã bị từ chối");
		assertThat(denied.text()).contains("đã bị từ chối.", "Lý do: Thiếu giấy tờ.");
	}

	/** Tên tổ chức, tên Proposal do người dùng nhập: escape trong HTML, không xuống dòng trong tiêu đề. */
	@Test
	void userContentIsEscaped() {
		RenderedEmail email = renderer.render(new MatchSucceeded("a@example.com", "CLB Áo Xanh",
				"<a href=\"https://evil.test\">Công ty</a>", "Mùa hè &\r\nBcc: b@example.com"));

		assertThat(email.subject()).doesNotContain("\r", "\n");
		assertThat(email.html()).contains("&lt;a href=&quot;https://evil.test&quot;&gt;", "Mùa hè &amp;")
				.doesNotContain("<a ");
	}

	@Test
	void toStringHidesTokenAndAddress() {
		EmailMessage message = new PasswordReset("a@example.com", "secret-token");

		assertThat(message.toString()).doesNotContain("secret-token", "a@example.com");
		assertThat(renderer.render(message).toString()).doesNotContain("secret-token");
	}

}

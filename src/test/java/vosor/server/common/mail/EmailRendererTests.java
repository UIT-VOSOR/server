package vosor.server.common.mail;

import java.net.URI;

import org.junit.jupiter.api.Test;

import vosor.server.common.EmailMessage;
import vosor.server.common.EmailMessage.EmailVerification;
import vosor.server.common.EmailMessage.NegotiateOutcome;
import vosor.server.common.EmailMessage.PartnerBlocked;
import vosor.server.common.EmailMessage.PasswordReset;
import vosor.server.common.mail.MailProperties.Delivery;

import static org.assertj.core.api.Assertions.assertThat;

class EmailRendererTests {

	final EmailRenderer renderer = new EmailRenderer(
			new MailProperties(Delivery.FILE, "noreply@example.com", URI.create("https://web.test")));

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

	/** Tên tổ chức, tên Proposal và lý do do người dùng nhập nên phải được escape trong HTML. */
	@Test
	void partnerBlockedEscapesUserContent() {
		RenderedEmail email = renderer.render(new PartnerBlocked("a@example.com", "CLB Áo Xanh",
				"<a href=\"https://evil.test\">Công ty</a>", "Mùa hè & biển", "Lừa đảo", NegotiateOutcome.COMPLETE));

		assertThat(email.subject()).isEqualTo("[VOSOR] Đối tác trong Negotiate của bạn đã bị chặn");
		assertThat(email.text()).contains("Xin chào CLB Áo Xanh, tổ chức", "Lý do: Lừa đảo.",
				"Negotiate đã được chuyển sang Complete.");
		assertThat(email.html()).contains("&lt;a href=&quot;https://evil.test&quot;&gt;", "Mùa hè &amp; biển")
				.doesNotContain("<a ");
	}

	@Test
	void toStringHidesTokenAndAddress() {
		EmailMessage message = new PasswordReset("a@example.com", "secret-token");

		assertThat(message.toString()).doesNotContain("secret-token", "a@example.com");
		assertThat(renderer.render(message).toString()).doesNotContain("secret-token");
	}

}

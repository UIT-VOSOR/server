package vosor.server.common.mail;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import vosor.server.common.EmailMessage;
import vosor.server.common.EmailMessage.EmailVerification;
import vosor.server.common.EmailMessage.MatchSucceeded;
import vosor.server.common.EmailMessage.PasswordReset;
import vosor.server.common.EmailMessage.VerificationAccepted;
import vosor.server.common.EmailMessage.VerificationDenied;

/** Dựng tiêu đề và nội dung tiếng Việt theo SRS (UC01-BR3, UC03-BR2, UC19-BR6, UC39-BR5). */
class EmailRenderer {

	/** Trang của Web nhận token trong link. */
	static final String VERIFY_EMAIL_PATH = "/verify-email";

	static final String RESET_PASSWORD_PATH = "/reset-password";

	private static final String SIGNATURE = "Trân trọng,\nĐội ngũ VOSOR";

	private final MailProperties properties;

	EmailRenderer(MailProperties properties) {
		this.properties = properties;
	}

	RenderedEmail render(EmailMessage message) {
		return switch (message) {
			case EmailVerification email -> render("[VOSOR] Xác thực email đăng ký tài khoản",
					List.of("Xin chào, cảm ơn bạn đã đăng ký tài khoản VOSOR.",
							"Vui lòng nhấn vào link sau để xác thực email:"),
					new Link("Xác thực email", link(VERIFY_EMAIL_PATH, email.token())),
					List.of("Link có hiệu lực trong 15 phút và chỉ dùng được một lần.",
							"Nếu bạn không thực hiện đăng ký, vui lòng bỏ qua email này."));
			case PasswordReset email -> render("[VOSOR] Đặt lại mật khẩu",
					List.of("Xin chào, chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản VOSOR của bạn.",
							"Nhấn vào link sau để đặt mật khẩu mới:"),
					new Link("Đặt lại mật khẩu", link(RESET_PASSWORD_PATH, email.token())),
					List.of("Link có hiệu lực trong 30 phút và chỉ dùng được một lần.",
							"Nếu bạn không yêu cầu, vui lòng bỏ qua email này."));
			case MatchSucceeded email -> render(
					"[VOSOR] Ghép đôi thành công: Negotiate cho %s đã được mở".formatted(email.proposalName()),
					List.of("Xin chào %s, bạn đã ghép đôi thành công với %s cho Proposal %s."
							.formatted(email.recipientName(), email.partnerName(), email.proposalName()),
							"Vui lòng đăng nhập VOSOR để bắt đầu Negotiate."),
					null, List.of());
			case VerificationAccepted email -> render("[VOSOR] Yêu cầu xác minh của bạn đã được chấp nhận",
					List.of("Xin chào %s, yêu cầu xác minh của bạn trên VOSOR đã được chấp nhận."
							.formatted(email.organizationName()), "Portfolio của bạn đã được gắn tick xanh."),
					null, List.of());
			case VerificationDenied email -> render("[VOSOR] Yêu cầu xác minh của bạn đã bị từ chối",
					List.of("Xin chào %s, yêu cầu xác minh của bạn trên VOSOR đã bị từ chối."
							.formatted(email.organizationName()), "Lý do: %s.".formatted(email.reason())),
					null, List.of());
		};
	}

	private String link(String path, String token) {
		return UriComponentsBuilder.fromUri(properties.webBaseUrl()).path(path).queryParam("token", "{token}")
				.encode().buildAndExpand(token).toUriString();
	}

	private static RenderedEmail render(String title, List<String> before, @Nullable Link link, List<String> after) {
		// Tiêu đề có thể chứa tên do người dùng nhập, header không được có ký tự xuống dòng
		String subject = title.replaceAll("\\s+", " ");
		List<String> text = new ArrayList<>(before);
		List<String> html = new ArrayList<>(before.stream().map(EmailRenderer::paragraph).toList());
		if (link != null) {
			text.add(link.url());
			html.add(link.html());
		}
		text.addAll(after);
		text.add(SIGNATURE);
		after.stream().map(EmailRenderer::paragraph).forEach(html::add);
		html.add(paragraph(SIGNATURE));
		return new RenderedEmail(subject, String.join("\n\n", text) + "\n", """
				<!DOCTYPE html>
				<html lang="vi">
				<head><meta charset="UTF-8"><title>%s</title></head>
				<body style="margin:0;padding:24px;font-family:Arial,sans-serif;font-size:16px;line-height:1.5;color:#1f2937">
				<div style="max-width:560px;margin:0 auto">
				%s
				</div>
				</body>
				</html>
				""".formatted(escape(subject), String.join("\n", html)));
	}

	private static String paragraph(String content) {
		return "<p>" + escape(content).replace("\n", "<br>") + "</p>";
	}

	private static String escape(String content) {
		return HtmlUtils.htmlEscape(content, "UTF-8");
	}

	private record Link(String label, String url) {

		/** Nút bấm, kèm địa chỉ đầy đủ để sao chép khi nút không dùng được. */
		String html() {
			String href = escape(url);
			return """
					<p><a href="%s" style="display:inline-block;padding:12px 20px;border-radius:6px;\
					background:#1d4ed8;color:#ffffff;text-decoration:none">%s</a></p>
					<p style="font-size:14px;word-break:break-all">Hoặc sao chép link: <a href="%s">%s</a></p>"""
					.formatted(href, escape(label), href, href);
		}

	}

}

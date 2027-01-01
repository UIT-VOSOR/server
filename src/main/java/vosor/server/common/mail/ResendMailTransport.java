package vosor.server.common.mail;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Gửi qua HTTPS API của Resend, vì Railway chặn SMTP. Đặc tả: https://resend.com/docs/api-reference/emails/send-email
 *
 * <p>Không dùng {@code Idempotency-Key}: mỗi lần thử lại sinh token mới nên nội dung khác đi, Resend sẽ trả lỗi 409.
 */
class ResendMailTransport implements MailTransport {

	static final String SENDER_NAME = "VOSOR";

	/** Đúng một địa chỉ, không có ký tự phân tách hay xuống dòng. */
	private static final Pattern SINGLE_ADDRESS = Pattern.compile("[^\\s\\p{Cntrl},;<>\"@]+@[^\\s\\p{Cntrl},;<>\"@]+");

	private final RestClient client;

	private final String from;

	ResendMailTransport(String baseUrl, String apiKey, String from) {
		JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		requests.setReadTimeout(Duration.ofSeconds(10));
		this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(requests)
				.defaultHeaders(headers -> headers.setBearerAuth(apiKey))
				// Resend từ chối (403) yêu cầu thiếu User-Agent
				.defaultHeader(HttpHeaders.USER_AGENT, "vosor-server").build();
		this.from = "%s <%s>".formatted(SENDER_NAME, from);
	}

	@Override
	public void deliver(String to, RenderedEmail email) {
		if (!SINGLE_ADDRESS.matcher(to).matches()) {
			throw new EmailDeliveryException(new IllegalArgumentException("địa chỉ người nhận không hợp lệ"));
		}
		try {
			client.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
					// Auto-Submitted: để hộp thư của người nhận không trả lời tự động
					.body(new SendRequest(from, List.of(to), email.subject(), email.text(), email.html(),
							Map.of("Auto-Submitted", "auto-generated")))
					.retrieve().toBodilessEntity();
		}
		catch (RestClientException ex) {
			throw new EmailDeliveryException(ex);
		}
	}

	private record SendRequest(String from, List<String> to, String subject, String text, String html,
			Map<String, String> headers) {

		/** Nội dung có thể chứa link kèm token. */
		@Override
		public String toString() {
			return "SendRequest[subject=%s]".formatted(subject);
		}

	}

}

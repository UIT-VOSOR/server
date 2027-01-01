package vosor.server.common.storage;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Nội dung URL có chữ ký; ký ở máy local nên không cần kết nối R2. */
class R2PresigningTests {

	final R2ObjectStore store = new R2ObjectStore(
			new R2Properties("https://account.r2.cloudflarestorage.com", "bucket", "key-id", "secret-value"));

	@Test
	void uploadUrlSignsSizeAndContentType() {
		URI url = store.presignPut("pending/logo/7/a.png", "image/png", 1234, Duration.ofMinutes(10));

		assertThat(url).hasScheme("https").hasHost("account.r2.cloudflarestorage.com")
				.hasPath("/bucket/pending/logo/7/a.png")
				.hasParameter("X-Amz-Expires", "600")
				.hasParameter("X-Amz-SignedHeaders", "content-length;content-type;host");
		assertThat(url.toString()).doesNotContain("secret-value").doesNotContainIgnoringCase("checksum");
	}

	@Test
	void downloadUrlKeepsVietnameseFileName() {
		URI url = store.presignGet("contract/7/a.pdf", "Hợp đồng.pdf", Duration.ofMinutes(5));

		assertThat(url).hasParameter("X-Amz-Expires", "300");
		assertThat(url.getQuery()).contains("response-content-disposition=attachment;")
				.contains("UTF-8''H%E1%BB%A3p%20%C4%91%E1%BB%93ng.pdf");
	}

}

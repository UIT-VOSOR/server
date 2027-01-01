package vosor.server.common.storage;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import vosor.server.common.BusinessException;
import vosor.server.common.FileCategory;
import vosor.server.common.FileStorage.UploadTicket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Chạy trên bucket R2 thật, chỉ khi có biến môi trường {@code R2_*} (xem CLAUDE.md). Mỗi test tự xóa file đã tạo.
 */
@EnabledIfEnvironmentVariable(named = "R2_ENDPOINT", matches = "https://.+")
class R2IntegrationTests {

	static final byte[] PDF = "%PDF-1.7\nnội dung".getBytes(StandardCharsets.UTF_8);

	static final String PDF_TYPE = "application/pdf";

	final R2ObjectStore store = new R2ObjectStore(new R2Properties(System.getenv("R2_ENDPOINT"),
			System.getenv("R2_BUCKET"), System.getenv("R2_ACCESS_KEY_ID"), System.getenv("R2_SECRET_ACCESS_KEY")));

	final DefaultFileStorage storage = new DefaultFileStorage(store);

	final HttpClient http = HttpClient.newHttpClient();

	final List<String> createdKeys = new ArrayList<>();

	@AfterEach
	void cleanUp() {
		createdKeys.forEach(store::delete);
	}

	@Test
	void uploadsConfirmsDownloadsAndDeletes() throws Exception {
		UploadTicket ticket = ticket(PDF.length);
		assertThat(put(ticket.url(), PDF_TYPE, PDF)).isEqualTo(200);

		String key = storage.confirmUpload(FileCategory.CONTRACT, 0, ticket.uploadKey());

		assertThat(store.size(ticket.uploadKey())).isEmpty();
		HttpResponse<byte[]> download = get(storage.createDownloadUrl(key, "Hợp đồng.pdf"));
		assertThat(download.statusCode()).isEqualTo(200);
		assertThat(download.body()).isEqualTo(PDF);
		assertThat(download.headers().firstValue("Content-Type")).contains(PDF_TYPE);
		assertThat(download.headers().firstValue("Content-Disposition")).get().asString().startsWith("attachment");

		storage.delete(key);
		assertThat(store.size(key)).isEmpty();
	}

	@Test
	void rejectsBodyThatDiffersFromSignedSizeOrType() throws Exception {
		UploadTicket ticket = ticket(PDF.length);

		assertThat(put(ticket.url(), PDF_TYPE, new byte[PDF.length + 1])).isEqualTo(403);
		assertThat(put(ticket.url(), "text/html", PDF)).isEqualTo(403);
		assertThat(store.size(ticket.uploadKey())).isEqualTo(OptionalLong.empty());
	}

	@Test
	void removesFileWithWrongContent() throws Exception {
		byte[] html = "<html></html>".getBytes(StandardCharsets.UTF_8);
		UploadTicket ticket = ticket(html.length);
		assertThat(put(ticket.url(), PDF_TYPE, html)).isEqualTo(200);

		assertThatExceptionOfType(BusinessException.class)
				.isThrownBy(() -> storage.confirmUpload(FileCategory.CONTRACT, 0, ticket.uploadKey()))
				.satisfies(ex -> assertThat(ex.getCode()).isEqualTo("INVALID_FILE"));

		assertThat(store.size(ticket.uploadKey())).isEmpty();
		assertThat(store.size(finalKey(ticket))).isEmpty();
	}

	@Test
	void missingUploadIsReported() {
		UploadTicket ticket = ticket(PDF.length);

		assertThatExceptionOfType(BusinessException.class)
				.isThrownBy(() -> storage.confirmUpload(FileCategory.CONTRACT, 0, ticket.uploadKey()))
				.satisfies(ex -> assertThat(ex.getCode()).isEqualTo("UPLOAD_NOT_FOUND"));
	}

	@Test
	void bucketIsNotReadableWithoutSignature() throws Exception {
		UploadTicket ticket = ticket(PDF.length);
		put(ticket.url(), PDF_TYPE, PDF);
		URI signed = storage.createDownloadUrl(ticket.uploadKey(), null);

		assertThat(get(signed).statusCode()).isEqualTo(200);
		assertThat(get(URI.create(signed.toString().split("\\?")[0])).statusCode()).isBetween(400, 403);
	}

	private UploadTicket ticket(long size) {
		UploadTicket ticket = storage.createUpload(FileCategory.CONTRACT, 0, PDF_TYPE, size);
		createdKeys.add(ticket.uploadKey());
		createdKeys.add(finalKey(ticket));
		return ticket;
	}

	private static String finalKey(UploadTicket ticket) {
		return ticket.uploadKey().substring(DefaultFileStorage.PENDING_PREFIX.length());
	}

	private int put(URI url, String contentType, byte[] body) throws IOException, InterruptedException {
		return http.send(HttpRequest.newBuilder(url).header("Content-Type", contentType)
				.PUT(BodyPublishers.ofByteArray(body)).build(), BodyHandlers.discarding()).statusCode();
	}

	private HttpResponse<byte[]> get(URI url) throws IOException, InterruptedException {
		return http.send(HttpRequest.newBuilder(url).build(), BodyHandlers.ofByteArray());
	}

}

package vosor.server.common.storage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import vosor.server.common.BusinessException;
import vosor.server.common.FileCategory;
import vosor.server.common.FileStorage.UploadTicket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Quy tắc tải file (C-INT-04): định dạng thật, dung lượng, thời hạn URL và phạm vi của khóa. */
class DefaultFileStorageTests {

	static final long ACCOUNT = 7;

	static final int MB = 1024 * 1024;

	static final String DOCX_TYPE = FileType.DOCX.contentType();

	final InMemoryObjectStore store = new InMemoryObjectStore();

	final DefaultFileStorage storage = new DefaultFileStorage(store);

	@ParameterizedTest
	@EnumSource(FileType.class)
	void acceptsEveryAllowedType(FileType type) throws IOException {
		FileCategory category = type == FileType.JPEG || type == FileType.PNG ? FileCategory.LOGO
				: FileCategory.CONTRACT;

		String key = upload(category, type.contentType(), sample(type));

		assertThat(key).startsWith(category.name().toLowerCase() + "/7/").endsWith("." + type.extension());
		assertThat(store.contains(key)).isTrue();
		assertThat(store.contains("pending/" + key)).isFalse();
	}

	@Test
	void urlsExpireAfterTenAndFiveMinutes() {
		UploadTicket ticket = storage.createUpload(FileCategory.LOGO, ACCOUNT, "image/png", 100);

		assertThat(ticket.url().getQuery()).contains("method=PUT", "expires=600");
		assertThat(ticket.expiresAt()).isCloseTo(Instant.now().plus(Duration.ofMinutes(10)),
				within(Duration.ofSeconds(5)));
		assertThat(ticket.toString()).doesNotContain("https://");
		assertThat(storage.createDownloadUrl("logo/7/a.png", null).getQuery()).contains("method=GET", "expires=300");
	}

	@ParameterizedTest
	@CsvSource({ "LOGO,image/png,5242880,true", "LOGO,image/png,5242881,false", "EVIDENCE,image/jpeg,5242881,false",
			"CONTRACT,application/pdf,10485760,true", "CONTRACT,application/pdf,10485761,false",
			"LOGO,image/png,0,false", "LOGO,image/gif,10,false", "LOGO,application/pdf,10,false",
			"CONTRACT,image/png,10,false", "CONTRACT,application/zip,10,false" })
	void checksDeclaredTypeAndSizeBeforeIssuingUrl(FileCategory category, String contentType, long size,
			boolean allowed) {
		if (allowed) {
			assertThat(storage.createUpload(category, ACCOUNT, contentType, size)).isNotNull();
		}
		else {
			assertCode("INVALID_FILE", () -> storage.createUpload(category, ACCOUNT, contentType, size));
		}
	}

	@Test
	void rejectsAndDeletesFileWhoseContentDoesNotMatch() {
		byte[] html = "<html></html>".getBytes(StandardCharsets.UTF_8);

		assertCode("INVALID_FILE", () -> upload(FileCategory.LOGO, "image/png", html));
		assertCode("INVALID_FILE", () -> upload(FileCategory.LOGO, "image/png", sample(FileType.JPEG)));
		assertCode("INVALID_FILE", () -> upload(FileCategory.CONTRACT, "application/pdf", html));
		assertThat(store.isEmpty()).isTrue();
	}

	@Test
	void rejectsZipThatIsNotPlainDocx() {
		assertCode("INVALID_FILE", () -> upload(FileCategory.CONTRACT, DOCX_TYPE,
				zip("[Content_Types].xml", "xl/workbook.xml")));
		assertCode("INVALID_FILE", () -> upload(FileCategory.CONTRACT, DOCX_TYPE,
				zip("[Content_Types].xml", "word/document.xml", "word/vbaProject.bin")));
		assertCode("INVALID_FILE", () -> upload(FileCategory.CONTRACT, DOCX_TYPE, new byte[] { 'P', 'K', 3, 4, 0 }));
		assertThat(store.isEmpty()).isTrue();
	}

	@Test
	void rejectsUploadedFileLargerThanLimitEvenIfDeclaredSmall() {
		UploadTicket ticket = storage.createUpload(FileCategory.LOGO, ACCOUNT, "image/png", 100);
		store.upload(ticket, Arrays.copyOf(sample(FileType.PNG), 5 * MB + 1));

		assertCode("INVALID_FILE", () -> storage.confirmUpload(FileCategory.LOGO, ACCOUNT, ticket.uploadKey()));
		assertThat(store.isEmpty()).isTrue();
	}

	@Test
	void reusingUploadUrlAfterConfirmationDoesNotChangeStoredFile() throws IOException {
		UploadTicket ticket = storage.createUpload(FileCategory.LOGO, ACCOUNT, "image/png", 100);
		store.upload(ticket, sample(FileType.PNG));
		String key = storage.confirmUpload(FileCategory.LOGO, ACCOUNT, ticket.uploadKey());

		store.upload(ticket, "<html>".getBytes(StandardCharsets.UTF_8));

		try (InputStream content = store.open(key)) {
			assertThat(content.readAllBytes()).isEqualTo(sample(FileType.PNG));
		}
	}

	@Test
	void uploadKeyIsBoundToAccountAndCategory() {
		UploadTicket ticket = storage.createUpload(FileCategory.LOGO, ACCOUNT, "image/png", 100);
		store.upload(ticket, sample(FileType.PNG));

		assertCode("UPLOAD_NOT_FOUND", () -> storage.confirmUpload(FileCategory.LOGO, 8, ticket.uploadKey()));
		assertCode("UPLOAD_NOT_FOUND",
				() -> storage.confirmUpload(FileCategory.EVIDENCE, ACCOUNT, ticket.uploadKey()));
		assertCode("UPLOAD_NOT_FOUND",
				() -> storage.confirmUpload(FileCategory.LOGO, ACCOUNT, "pending/logo/7/../8/x.png"));
		assertThat(storage.confirmUpload(FileCategory.LOGO, ACCOUNT, ticket.uploadKey())).isNotBlank();
	}

	@Test
	void confirmingBeforeUploadFails() {
		UploadTicket ticket = storage.createUpload(FileCategory.LOGO, ACCOUNT, "image/png", 100);

		assertCode("UPLOAD_NOT_FOUND", () -> storage.confirmUpload(FileCategory.LOGO, ACCOUNT, ticket.uploadKey()));
	}

	@Test
	void doesNotKeepUncheckedCopyWhenCheckFails() {
		InMemoryObjectStore failing = new InMemoryObjectStore() {
			@Override
			public InputStream open(String key) {
				throw new IllegalStateException("mất kết nối");
			}
		};
		DefaultFileStorage failingStorage = new DefaultFileStorage(failing);
		UploadTicket ticket = failingStorage.createUpload(FileCategory.LOGO, ACCOUNT, "image/png", 100);
		failing.upload(ticket, sample(FileType.PNG));

		assertThatThrownBy(() -> failingStorage.confirmUpload(FileCategory.LOGO, ACCOUNT, ticket.uploadKey()))
				.isInstanceOf(IllegalStateException.class);

		assertThat(failing.contains(ticket.uploadKey().substring("pending/".length()))).isFalse();
		// File tạm còn nguyên để client xác nhận lại
		assertThat(failing.contains(ticket.uploadKey())).isTrue();
	}

	private String upload(FileCategory category, String contentType, byte[] content) {
		UploadTicket ticket = storage.createUpload(category, ACCOUNT, contentType, content.length);
		store.upload(ticket, content);
		return storage.confirmUpload(category, ACCOUNT, ticket.uploadKey());
	}

	private static void assertCode(String code, ThrowingCallable call) {
		assertThatExceptionOfType(BusinessException.class).isThrownBy(call)
				.satisfies(ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	private static byte[] sample(FileType type) {
		return switch (type) {
			case JPEG -> new byte[] { (byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 0, 16 };
			case PNG -> new byte[] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0 };
			case PDF -> "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
			case DOCX -> zip("[Content_Types].xml", "word/document.xml");
		};
	}

	private static byte[] zip(String... entries) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			for (String entry : entries) {
				zip.putNextEntry(new ZipEntry(entry));
				zip.write("<xml/>".getBytes(StandardCharsets.UTF_8));
				zip.closeEntry();
			}
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		return out.toByteArray();
	}

}

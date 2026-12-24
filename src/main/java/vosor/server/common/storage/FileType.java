package vosor.server.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/** Định dạng file được phép, nhận biết bằng nội dung thật thay vì tên file hay {@code Content-Type}. */
enum FileType {

	JPEG("image/jpeg", "jpg", 5, HexFormat.of().parseHex("ffd8ff")),

	PNG("image/png", "png", 5, HexFormat.of().parseHex("89504e470d0a1a0a")),

	PDF("application/pdf", "pdf", 10, "%PDF-".getBytes(StandardCharsets.US_ASCII)),

	DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx", 10,
			HexFormat.of().parseHex("504b0304")) {

		/** DOCX là file ZIP, nên phải xem bên trong để phân biệt với XLSX, JAR... */
		@Override
		boolean matches(InputStream content) throws IOException {
			Path file = Files.createTempFile("vosor-upload-", ".zip");
			try {
				Files.copy(content, file, StandardCopyOption.REPLACE_EXISTING);
				// ZipFile chỉ đọc mục lục, không giải nén nên không bị zip bomb
				try (ZipFile zip = new ZipFile(file.toFile())) {
					return zip.getEntry("[Content_Types].xml") != null && zip.getEntry("word/document.xml") != null
							// Tài liệu có macro (DOCM đổi đuôi)
							&& zip.getEntry("word/vbaProject.bin") == null;
				}
				catch (ZipException ex) {
					return false;
				}
			}
			finally {
				Files.deleteIfExists(file);
			}
		}

	};

	private final String contentType;

	private final String extension;

	private final long maxSize;

	private final byte[] magic;

	FileType(String contentType, String extension, int maxMegabytes, byte[] magic) {
		this.contentType = contentType;
		this.extension = extension;
		this.maxSize = maxMegabytes * 1024L * 1024L;
		this.magic = magic;
	}

	String contentType() {
		return contentType;
	}

	String extension() {
		return extension;
	}

	boolean allowsSize(long size) {
		return size > 0 && size <= maxSize;
	}

	/** Nội dung có đúng định dạng này không. Nơi gọi phải kiểm tra dung lượng trước. */
	boolean matches(InputStream content) throws IOException {
		return Arrays.equals(content.readNBytes(magic.length), magic);
	}

}

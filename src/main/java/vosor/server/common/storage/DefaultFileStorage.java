package vosor.server.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;

import vosor.server.common.BusinessException;
import vosor.server.common.FileCategory;
import vosor.server.common.FileStorage;

/**
 * Quy tắc tải file, độc lập với nhà cung cấp.
 *
 * <p>URL tải lên trỏ tới khóa tạm dưới {@value #PENDING_PREFIX}. Khi xác nhận, file được sao chép sang khóa chính thức
 * rồi mới kiểm tra trên bản sao: URL tải lên còn hạn cũng không thay được nội dung đã kiểm tra. File tạm không được xác
 * nhận do lifecycle rule của bucket xóa.
 */
class DefaultFileStorage implements FileStorage {

	static final Duration UPLOAD_TIME_TO_LIVE = Duration.ofMinutes(10);

	static final Duration DOWNLOAD_TIME_TO_LIVE = Duration.ofMinutes(5);

	static final String PENDING_PREFIX = "pending/";

	private static final Pattern RANDOM_NAME = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

	private final ObjectStore store;

	DefaultFileStorage(ObjectStore store) {
		this.store = store;
	}

	@Override
	public UploadTicket createUpload(FileCategory category, long accountId, String contentType, long size) {
		FileType type = allowedTypes(category).stream()
				.filter(candidate -> candidate.contentType().equalsIgnoreCase(contentType) && candidate.allowsSize(size))
				.findFirst()
				.orElseThrow(() -> invalidFile(category));
		String key = pendingFolder(category, accountId) + UUID.randomUUID() + "." + type.extension();
		Instant expiresAt = Instant.now().plus(UPLOAD_TIME_TO_LIVE);
		URI url = store.presignPut(key, type.contentType(), size, UPLOAD_TIME_TO_LIVE);
		return new UploadTicket(key, url, type.contentType(), expiresAt);
	}

	@Override
	public String confirmUpload(FileCategory category, long accountId, String uploadKey) {
		FileType type = typeOfPendingKey(category, accountId, uploadKey);
		String key = uploadKey.substring(PENDING_PREFIX.length());
		if (!store.copy(uploadKey, key, type.contentType())) {
			throw uploadNotFound();
		}
		boolean valid = false;
		try {
			valid = isValid(key, type);
		}
		finally {
			// Kể cả khi kiểm tra gặp lỗi: không để lại bản sao chưa được kiểm tra
			if (!valid) {
				store.delete(key);
			}
		}
		store.delete(uploadKey);
		if (!valid) {
			throw invalidFile(category);
		}
		return key;
	}

	@Override
	public URI createDownloadUrl(String key, @Nullable String downloadName) {
		return store.presignGet(key, downloadName, DOWNLOAD_TIME_TO_LIVE);
	}

	@Override
	public void delete(String key) {
		store.delete(key);
	}

	private boolean isValid(String key, FileType type) {
		OptionalLong size = store.size(key);
		if (size.isEmpty() || !type.allowsSize(size.getAsLong())) {
			return false;
		}
		try (InputStream content = store.open(key)) {
			return type.matches(content);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	/** Khóa do client gửi lại: chỉ chấp nhận đúng dạng đã cấp cho tài khoản và loại file này. */
	private static FileType typeOfPendingKey(FileCategory category, long accountId, String uploadKey) {
		String folder = pendingFolder(category, accountId);
		if (uploadKey.startsWith(folder)) {
			String name = uploadKey.substring(folder.length());
			for (FileType type : allowedTypes(category)) {
				String suffix = "." + type.extension();
				if (name.endsWith(suffix)
						&& RANDOM_NAME.matcher(name.substring(0, name.length() - suffix.length())).matches()) {
					return type;
				}
			}
		}
		throw uploadNotFound();
	}

	private static String pendingFolder(FileCategory category, long accountId) {
		return PENDING_PREFIX + category.name().toLowerCase(Locale.ROOT) + "/" + accountId + "/";
	}

	private static List<FileType> allowedTypes(FileCategory category) {
		return switch (category) {
			case LOGO, EVIDENCE -> List.of(FileType.JPEG, FileType.PNG);
			case CONTRACT -> List.of(FileType.PDF, FileType.DOCX);
		};
	}

	private static BusinessException invalidFile(FileCategory category) {
		String message = switch (category) {
			// MSG 16
			case LOGO, EVIDENCE -> "Ảnh phải có định dạng JPG hoặc PNG, dung lượng tối đa 5MB.";
			// MSG 17
			case CONTRACT -> "File hợp đồng phải có định dạng PDF hoặc DOCX, dung lượng tối đa 10MB.";
		};
		return new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_FILE", message);
	}

	private static BusinessException uploadNotFound() {
		return new BusinessException(HttpStatus.BAD_REQUEST, "UPLOAD_NOT_FOUND",
				"Không tìm thấy file đã tải lên. Vui lòng tải lại file.");
	}

}

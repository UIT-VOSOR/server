package vosor.server.common;

import java.net.URI;
import java.time.Instant;

import org.jspecify.annotations.Nullable;

/**
 * Kho file riêng tư (AD-09). Client tải lên, tải xuống trực tiếp bằng URL có chữ ký, file không đi qua Backend.
 *
 * <p>Tải lên gồm ba bước:
 * <ol>
 * <li>{@link #createUpload}: client khai báo định dạng, kích thước và nhận URL.</li>
 * <li>Client gửi file bằng {@code PUT} tới URL, với đúng {@code Content-Type} và kích thước đã khai báo.</li>
 * <li>{@link #confirmUpload}: Backend kiểm tra file thật rồi trả về khóa để lưu vào CSDL.</li>
 * </ol>
 *
 * <p>Module gọi chịu trách nhiệm kiểm tra quyền trên đối tượng trước khi cấp URL. Các phương thức gọi dịch vụ ngoài, nên
 * tránh gọi trong giao dịch CSDL.
 */
public interface FileStorage {

	/**
	 * Cấp URL tải lên, hạn 10 phút.
	 *
	 * @throws BusinessException {@code INVALID_FILE} nếu định dạng hoặc kích thước khai báo không được phép
	 */
	UploadTicket createUpload(FileCategory category, long accountId, String contentType, long size);

	/**
	 * Kiểm tra dung lượng và định dạng thật của file đã tải lên, rồi chuyển sang khóa chính thức.
	 *
	 * @param accountId tài khoản đã xin URL; khóa của tài khoản khác bị từ chối
	 * @return khóa để lưu vào CSDL
	 * @throws BusinessException {@code UPLOAD_NOT_FOUND} nếu chưa có file ở khóa này, {@code INVALID_FILE} nếu file
	 * không đạt (file bị xóa)
	 */
	String confirmUpload(FileCategory category, long accountId, String uploadKey);

	/**
	 * Cấp URL tải xuống, hạn 5 phút.
	 *
	 * @param downloadName tên file khi lưu về máy; {@code null} thì trình duyệt mở trực tiếp (ảnh)
	 */
	URI createDownloadUrl(String key, @Nullable String downloadName);

	/** Xóa file; không báo lỗi nếu file không còn. */
	void delete(String key);

	/**
	 * @param uploadKey khóa tạm, gửi lại khi xác nhận
	 * @param url đích của request {@code PUT}
	 * @param contentType giá trị bắt buộc của header {@code Content-Type}
	 */
	record UploadTicket(String uploadKey, URI url, String contentType, Instant expiresAt) {

		/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
		@Override
		public String toString() {
			return "UploadTicket[uploadKey=%s, expiresAt=%s]".formatted(uploadKey, expiresAt);
		}

	}

}

package vosor.server.portfolio.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.application.CustomField;
import vosor.server.portfolio.application.PackageContent;

public interface PackageRepository {

	Optional<PackageData> find(long packageId);

	/** Package của một Sponsor, mới nhất trước. */
	CursorPage<PackageData> findByOwner(long sponsorPortfolioId, CursorPageRequest page);

	/** Khóa Package tới hết giao dịch rồi đọc. */
	Optional<PackageData> lock(long packageId);

	long create(long sponsorPortfolioId, PackageContent content);

	/**
	 * Thay toàn bộ nội dung, trừ trạng thái. Hiện vật có id được sửa tại chỗ, để mục checklist sinh từ nó không mất
	 * liên kết (UC16-BR3).
	 */
	void update(long packageId, PackageContent content);

	void updateStatus(long packageId, OpenStatus status);

	/** @return {@code false} nếu có bản ghi đính kèm tham chiếu tới Package; khi đó giao dịch phải được hủy */
	boolean delete(long packageId);

	record PackageData(PackageInfo info, List<CustomField> customFields, Instant createdAt, Instant updatedAt) {
	}

}

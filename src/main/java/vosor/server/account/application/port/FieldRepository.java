package vosor.server.account.application.port;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.account.application.port.PortfolioRepository.FieldItem;

/** Danh mục lĩnh vực do Quản trị viên quản lý ({@code fields}, BR04). */
public interface FieldRepository {

	/** Mọi lĩnh vực, xếp theo tên. */
	List<FieldItem> findAll();

	boolean allExist(Set<Long> ids);

	/** Số tổ chức đang dùng, theo id lĩnh vực; lĩnh vực chưa dùng thì không có trong kết quả. */
	Map<Long, Long> countOrganizations();

	/** Đọc và khóa lĩnh vực tới hết giao dịch. */
	Optional<FieldItem> lock(long fieldId);

	/** @throws org.springframework.dao.DuplicateKeyException nếu trùng tên */
	FieldItem create(String name, @Nullable String description, long adminId);

	/** @throws org.springframework.dao.DuplicateKeyException nếu trùng tên lĩnh vực khác */
	void update(FieldItem field);

	/** @throws org.springframework.dao.DataIntegrityViolationException nếu lĩnh vực đang được dùng */
	void delete(long fieldId);

}

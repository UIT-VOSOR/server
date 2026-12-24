package vosor.server.account.application.port;

import java.util.List;
import java.util.Set;

import vosor.server.account.application.port.PortfolioRepository.FieldItem;

/** Danh mục lĩnh vực do Quản trị viên quản lý ({@code fields}, BR04). */
public interface FieldRepository {

	/** Mọi lĩnh vực, xếp theo tên. */
	List<FieldItem> findAll();

	boolean allExist(Set<Long> ids);

}

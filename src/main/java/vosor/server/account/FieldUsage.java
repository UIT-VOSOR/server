package vosor.server.account;

import java.util.Map;

/**
 * Số Proposal, Package đang dùng từng lĩnh vực (UC64-BR1). Module {@code portfolio} cài đặt, vì account không gọi ngược
 * module nghiệp vụ.
 */
public interface FieldUsage {

	/** @return số lượng theo id lĩnh vực; lĩnh vực chưa dùng thì không có trong kết quả */
	Map<Long, UsageCount> countByField();

	record UsageCount(long proposals, long packages) {
	}

}

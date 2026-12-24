package vosor.server.administration.application.port;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import vosor.server.administration.ReportAction;
import vosor.server.administration.ReportStatus;
import vosor.server.administration.ReportTargetType;
import vosor.server.administration.application.ReportData;

/** Báo cáo vi phạm và biện pháp xử lý ({@code violation_reports}, {@code report_actions}). */
public interface ReportRepository {

	/** @return id báo cáo; rỗng nếu người gửi đang có báo cáo chờ xử lý về cùng đối tượng */
	OptionalLong create(long reporterAccountId, ReportTargetType targetType, long targetId, String reason);

	Optional<ReportData> find(long reportId);

	/** Đọc và khóa báo cáo tới hết giao dịch, để hai Quản trị viên không cùng xử lý. */
	Optional<ReportData> lock(long reportId);

	Page<ReportData> search(@Nullable ReportStatus status, @Nullable ReportTargetType targetType, Pageable pageable);

	/** Biện pháp đã áp dụng, theo id báo cáo. */
	Map<Long, Set<ReportAction>> findActions(Collection<Long> reportIds);

	void close(long reportId, ReportStatus status, Set<ReportAction> actions, long adminId, @Nullable String note,
			Instant now);

	long countPending();

}

package vosor.server.portfolio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Proposal theo thông tin hiện hành.
 *
 * @param endDate {@code null} nếu diễn ra trong một ngày
 * @param requiredBudget ngân sách cần, VNĐ
 */
public record ProposalInfo(long id, long volunteerPortfolioId, String name, @Nullable String description,
		@Nullable Integer participantCount, @Nullable ScaleLevel scaleLevel, @Nullable String location,
		LocalDate startDate, @Nullable LocalDate endDate, @Nullable BigDecimal requiredBudget,
		@Nullable String offeredBenefits, OpenStatus status, List<Long> fieldIds) {

	public boolean isOpen() {
		return status == OpenStatus.OPEN;
	}

}

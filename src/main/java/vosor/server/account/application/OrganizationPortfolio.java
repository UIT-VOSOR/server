package vosor.server.account.application;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.account.application.port.PortfolioRepository.PortfolioData;

/**
 * Portfolio để hiển thị.
 *
 * @param logoUrl URL có chữ ký, hạn 5 phút
 * @param warnings lịch sử cảnh cáo, mới nhất trước
 */
public record OrganizationPortfolio(PortfolioData data, @Nullable URI logoUrl, List<WarningEntry> warnings) {

	/** Một khoảng thời gian bị cảnh cáo, từ {@code startedAt} tới {@code endsAt}. */
	public record WarningEntry(String message, Instant startedAt, Instant endsAt, boolean active) {
	}

	/** URL có chữ ký là bí mật tạm thời, không để lọt vào log. */
	@Override
	public String toString() {
		return "OrganizationPortfolio[accountId=%d]".formatted(data.accountId());
	}

}

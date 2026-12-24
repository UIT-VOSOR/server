package vosor.server.administration.adapter.in.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

import vosor.server.account.AccountStatistics.AccountFigures;
import vosor.server.administration.application.PlatformStatistics;
import vosor.server.marketplace.MarketplaceStatistics.MarketplaceFigures;

record StatisticsResponse(
		@Schema(description = "Ngày đầu của khoảng thời gian (GMT+7)") LocalDate from,
		@Schema(description = "Ngày cuối, tính cả ngày này") LocalDate to,
		@Schema(description = "Số hiện tại, không theo khoảng thời gian") OverviewResponse overview,
		@Schema(description = "Số phát sinh trong khoảng thời gian") ActivityResponse activity) {

	record OverviewResponse(
			@Schema(description = "Số Volunteer đã xác thực email") long volunteers,
			@Schema(description = "Số Sponsor đã xác thực email") long sponsors,
			long pendingVerificationRequests,
			long pendingReports,
			@Schema(description = "Số tổ chức đang bị cảnh cáo") long warnedOrganizations,
			@Schema(description = "Số tổ chức đang bị chặn") long blockedOrganizations,
			long openProposals,
			long openPackages) {
	}

	record ActivityResponse(
			@Schema(description = "Volunteer mới đăng ký, đã xác thực email") long newVolunteers,
			@Schema(description = "Sponsor mới đăng ký, đã xác thực email") long newSponsors,
			@Schema(description = "Bài đăng, không tính bài đã xóa") long posts,
			@Schema(description = "Yêu cầu Apply, không tính yêu cầu đã xóa hoặc đã gửi lại") long applyRequests,
			@Schema(description = "Yêu cầu Interest, không tính yêu cầu đã xóa hoặc đã gửi lại")
			long interestRequests) {
	}

	static StatisticsResponse of(PlatformStatistics statistics) {
		AccountFigures accounts = statistics.accounts();
		MarketplaceFigures marketplace = statistics.marketplace();
		return new StatisticsResponse(statistics.from(), statistics.to(),
				new OverviewResponse(accounts.volunteers(), accounts.sponsors(),
						accounts.pendingVerificationRequests(), statistics.pendingReports(), accounts.warned(),
						accounts.blocked(), statistics.open().proposals(), statistics.open().packages()),
				new ActivityResponse(accounts.newVolunteers(), accounts.newSponsors(), marketplace.posts(),
						marketplace.applyRequests(), marketplace.interestRequests()));
	}

}

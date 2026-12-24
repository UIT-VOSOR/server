package vosor.server.administration.adapter.in.web;

import java.time.Instant;

import vosor.server.administration.ReportStatus;
import vosor.server.administration.ReportTargetType;
import vosor.server.administration.application.ReportData;

record SubmittedReportResponse(long id, ReportTargetType targetType, long targetId, String reason,
		ReportStatus status, Instant createdAt) {

	static SubmittedReportResponse of(ReportData report) {
		return new SubmittedReportResponse(report.id(), report.targetType(), report.targetId(), report.reason(),
				report.status(), report.createdAt());
	}

}

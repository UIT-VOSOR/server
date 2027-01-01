package vosor.server.administration.application;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

import vosor.server.administration.ReportStatus;
import vosor.server.administration.ReportTargetType;

/** Báo cáo vi phạm như lưu trong {@code violation_reports}. */
public record ReportData(long id, long reporterAccountId, ReportTargetType targetType, long targetId, String reason,
		ReportStatus status, Instant createdAt, @Nullable Long handledBy, @Nullable Instant handledAt,
		@Nullable String adminNote) {
}

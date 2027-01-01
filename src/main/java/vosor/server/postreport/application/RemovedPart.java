package vosor.server.postreport.application;

import org.jspecify.annotations.Nullable;

/**
 * Nội dung vừa bị xóa do vi phạm.
 *
 * @param reviewerAccountId bên đánh giá; {@code null} nếu là ảnh minh chứng, do Volunteer nộp
 */
public record RemovedPart(long postReportId, long negotiateId, @Nullable Long reviewerAccountId) {
}

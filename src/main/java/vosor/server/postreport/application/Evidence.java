package vosor.server.postreport.application;

import org.jspecify.annotations.Nullable;

/** Ảnh minh chứng trả quyền lợi chưa bị xóa. */
public record Evidence(long id, long postReportId, String imageKey, @Nullable String caption) {
}

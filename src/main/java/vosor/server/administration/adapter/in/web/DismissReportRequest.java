package vosor.server.administration.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

record DismissReportRequest(@Schema(description = "Ghi chú nội bộ của Quản trị viên") @Nullable String note) {
}

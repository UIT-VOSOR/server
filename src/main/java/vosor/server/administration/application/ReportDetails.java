package vosor.server.administration.application;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import vosor.server.account.Organization;
import vosor.server.administration.ReportAction;

/**
 * Báo cáo để hiển thị cho Quản trị viên (UC44-BR1).
 *
 * @param reported tổ chức bị báo cáo, hoặc chủ của nội dung bị báo cáo
 * @param postCaption chỉ có với báo cáo bài đăng
 * @param targetDeleted bài đăng bị báo cáo đã bị xóa
 * @param actions biện pháp đã áp dụng
 */
public record ReportDetails(ReportData report, Organization reporter, Organization reported,
		@Nullable String postCaption, boolean targetDeleted, Set<ReportAction> actions) {
}

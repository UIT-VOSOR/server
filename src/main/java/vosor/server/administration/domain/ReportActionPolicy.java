package vosor.server.administration.domain;

import java.util.Set;

import vosor.server.administration.ReportAction;
import vosor.server.administration.ReportTargetType;

/** Biện pháp được phép theo loại đối tượng bị báo cáo (BR02, UC44-BR4, UC44-BR5). */
public final class ReportActionPolicy {

	private ReportActionPolicy() {
	}

	/**
	 * Portfolio: Cảnh cáo hoặc Chặn. Bài đăng: xóa kèm Cảnh cáo; bài đã bị xóa từ trước thì chỉ Cảnh cáo.
	 *
	 * @param targetDeleted đối tượng đã bị xóa trước khi xử lý
	 */
	public static boolean allows(ReportTargetType target, boolean targetDeleted, Set<ReportAction> actions) {
		return switch (target) {
			case PORTFOLIO -> actions.equals(Set.of(ReportAction.WARN)) || actions.equals(Set.of(ReportAction.BLOCK));
			case POST -> actions.equals(targetDeleted ? Set.of(ReportAction.WARN)
					: Set.of(ReportAction.DELETE_POST, ReportAction.WARN));
		};
	}

}

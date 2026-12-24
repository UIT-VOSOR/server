package vosor.server.portfolio.application;

import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import vosor.server.account.FieldCatalog;
import vosor.server.common.BusinessException;
import vosor.server.portfolio.AttachmentUsage;

/** Quy tắc chung của Proposal và Package. */
@Component
class AttachmentRules {

	private final List<AttachmentUsage> usages;

	private final FieldCatalog fields;

	AttachmentRules(List<AttachmentUsage> usages, FieldCatalog fields) {
		this.usages = usages;
		this.fields = fields;
	}

	void requireFields(Set<Long> fieldIds) {
		if (!fields.allExist(fieldIds)) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "FIELD_NOT_FOUND",
					"Lĩnh vực không còn trong danh mục. Vui lòng chọn lại.");
		}
	}

	void requireProposalClosable(long proposalId) {
		requireNotInUse(usages.stream().anyMatch(usage -> usage.isProposalInUse(proposalId)));
	}

	void requirePackageClosable(long packageId) {
		requireNotInUse(usages.stream().anyMatch(usage -> usage.isPackageInUse(packageId)));
	}

	/** MSG 37. */
	private static void requireNotInUse(boolean inUse) {
		if (inUse) {
			throw new BusinessException(HttpStatus.CONFLICT, "ATTACHMENT_IN_USE",
					"Không thể chuyển sang Closed vì mục này đang được đính kèm vào phiên Present đang chờ hoặc đang "
							+ "diễn ra, hoặc liên kết với Negotiate đang Pending.");
		}
	}

	/** MSG 29. */
	static BusinessException alreadyAttached() {
		return new BusinessException(HttpStatus.CONFLICT, "ALREADY_ATTACHED",
				"Không thể xóa vì mục này đã từng được đính kèm. Bạn chỉ có thể chuyển sang Closed.");
	}

}

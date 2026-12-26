package vosor.server.negotiate.application;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.negotiate.application.port.ChecklistRepository;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.negotiate.domain.Negotiate;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageType;
import vosor.server.portfolio.ProposalPackageCatalog;

/** Chọn các Package áp dụng cho Negotiate và sinh checklist (UC59, BR09, BR23). */
@Service
public class PackageSelectionService {

	private final NegotiateAccess access;

	private final NegotiateRepository negotiates;

	private final ChecklistRepository checklists;

	private final ProposalPackageCatalog catalog;

	private final NegotiateChanges changes;

	PackageSelectionService(NegotiateAccess access, NegotiateRepository negotiates, ChecklistRepository checklists,
			ProposalPackageCatalog catalog, NegotiateChanges changes) {
		this.access = access;
		this.negotiates = negotiates;
		this.checklists = checklists;
		this.catalog = catalog;
		this.changes = changes;
	}

	/** @param packageIds toàn bộ Package áp dụng; Package không có trong danh sách bị bỏ chọn */
	@Transactional
	public void select(AuthenticatedUser user, long negotiateId, Set<Long> packageIds) {
		Negotiate negotiate = access.lockPending(user, negotiateId);
		Map<Long, PackageInfo> found = catalog.findPackages(packageIds);
		if (found.size() != packageIds.size() || found.values().stream()
				.anyMatch(item -> item.sponsorPortfolioId() != negotiate.sponsorPortfolioId())) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "ATTACHMENT_NOT_FOUND",
					"Không tìm thấy Package trong portfolio của Sponsor.");
		}
		negotiates.replacePackages(negotiateId, packageIds, user.id());
		// Đọc lại sau khi ghi: khóa ngoại đã giữ Package, nên Sponsor không thể đóng hay sửa Package xen vào nữa
		Map<Long, PackageInfo> packages = catalog.findPackages(packageIds);
		if (!packages.values().stream().allMatch(PackageInfo::isOpen)) {
			// MSG 31
			throw new BusinessException(HttpStatus.CONFLICT, "ATTACHMENT_NOT_OPEN",
					"Phần đính kèm phải ở trạng thái Open.");
		}
		if (!packages.isEmpty() && checklists.findByNegotiates(List.of(negotiateId)).isEmpty()) {
			new TreeSet<>(packageIds).forEach(id -> generateItems(negotiateId, packages.get(id)));
			changes.undoSign(negotiate);
		}
	}

	private void generateItems(long negotiateId, PackageInfo source) {
		if (source.type() == PackageType.CASH) {
			checklists.addFromPackage(negotiateId, new ChecklistContent(ChecklistItem.Type.CASH, source.name(),
					source.cashAmount(), null, null), source.id(), null);
			return;
		}
		for (PackageInfo.Item item : source.items()) {
			checklists.addFromPackage(negotiateId, new ChecklistContent(ChecklistItem.Type.IN_KIND, item.name(), null,
					item.quantity(), item.unit()), source.id(), item.id());
		}
	}

}

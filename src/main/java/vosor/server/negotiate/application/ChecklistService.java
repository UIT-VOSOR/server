package vosor.server.negotiate.application;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.negotiate.NegotiateUpdatedEvent;
import vosor.server.negotiate.application.port.ChecklistRepository;
import vosor.server.negotiate.domain.Negotiate;

/** Soạn checklist tài trợ bằng tay (UC56, BR09). */
@Service
@Transactional
public class ChecklistService {

	private final NegotiateAccess access;

	private final ChecklistRepository checklists;

	private final NegotiateChanges changes;

	ChecklistService(NegotiateAccess access, ChecklistRepository checklists, NegotiateChanges changes) {
		this.access = access;
		this.checklists = checklists;
		this.changes = changes;
	}

	public void add(AuthenticatedUser user, long negotiateId, ChecklistContent content) {
		Negotiate negotiate = access.lockActive(user, negotiateId);
		requireUnlocked(items(negotiateId));
		checklists.add(negotiateId, content, user.id());
		changed(user, negotiate);
	}

	/** Loại mục không đổi được; muốn đổi thì thêm mục mới. */
	public void update(AuthenticatedUser user, long negotiateId, long itemId, ChecklistContent content) {
		Negotiate negotiate = access.lockActive(user, negotiateId);
		ChecklistItem item = requireEditable(negotiateId, itemId);
		if (item.type() != content.type()) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "CHECKLIST_TYPE_FIXED",
					"Không thể đổi loại của mục checklist. Vui lòng thêm mục mới.");
		}
		if (!content.equals(ChecklistContent.of(item))) {
			checklists.update(itemId, content);
			changed(user, negotiate);
		}
	}

	/** Chỉ khi {@code PENDING}, nên không thể làm checklist tick đủ bằng cách xóa mục còn lại. */
	public void remove(AuthenticatedUser user, long negotiateId, long itemId) {
		Negotiate negotiate = access.lockPending(user, negotiateId);
		requireEditable(negotiateId, itemId);
		checklists.delete(itemId);
		changed(user, negotiate);
	}

	private void changed(AuthenticatedUser user, Negotiate negotiate) {
		if (negotiate.isPending()) {
			changes.undoSign(negotiate);
		}
		changes.notifyPartner(user, negotiate, NegotiateUpdatedEvent.Change.CHECKLIST);
	}

	private ChecklistItem requireEditable(long negotiateId, long itemId) {
		List<ChecklistItem> items = items(negotiateId);
		ChecklistItem item = items.stream().filter(candidate -> candidate.id() == itemId).findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("mục checklist", itemId));
		requireUnlocked(items);
		if (checklists.hasActivePayment(itemId)) {
			throw new BusinessException(HttpStatus.CONFLICT, "CHECKLIST_ITEM_IN_PAYMENT",
					"Khoản này đang có đơn thanh toán chờ hoặc đã thanh toán nên không sửa, xóa được.");
		}
		return item;
	}

	/** Tick đủ thì khóa hoàn toàn (BR09). */
	private static void requireUnlocked(List<ChecklistItem> items) {
		if (!items.isEmpty() && items.stream().allMatch(ChecklistItem::received)) {
			throw new BusinessException(HttpStatus.CONFLICT, "CHECKLIST_LOCKED",
					"Checklist đã được tick đủ nên không thay đổi được nữa.");
		}
	}

	private List<ChecklistItem> items(long negotiateId) {
		return checklists.findByNegotiates(List.of(negotiateId));
	}

}

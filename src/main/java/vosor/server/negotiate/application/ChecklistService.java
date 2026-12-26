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

/** Soạn checklist tài trợ bằng tay (UC56) và tick hiện vật đã nhận (UC41, BR09). */
@Service
@Transactional
public class ChecklistService {

	private final NegotiateAccess access;

	private final ChecklistRepository checklists;

	private final ChecklistReceipts receipts;

	private final NegotiateChanges changes;

	ChecklistService(NegotiateAccess access, ChecklistRepository checklists, ChecklistReceipts receipts,
			NegotiateChanges changes) {
		this.access = access;
		this.checklists = checklists;
		this.receipts = receipts;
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

	/** Khoản hiện kim chỉ do hệ thống tick khi đã thanh toán. Gửi lại trạng thái hiện tại thì không đổi gì. */
	public void setReceived(AuthenticatedUser user, long negotiateId, long itemId, boolean received) {
		Negotiate negotiate = access.lockSigned(user, negotiateId);
		List<ChecklistItem> items = items(negotiateId);
		ChecklistItem item = requireItem(items, itemId);
		if (item.type() != ChecklistItem.Type.IN_KIND) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "CHECKLIST_ITEM_NOT_IN_KIND",
					"Khoản hiện kim do hệ thống tự ghi nhận khi thanh toán thành công.");
		}
		if (received == item.received()) {
			return;
		}
		requireUnlocked(items);
		if (received) {
			receipts.receive(negotiate, itemId);
		}
		else {
			checklists.updateReceived(itemId, false);
		}
	}

	private void changed(AuthenticatedUser user, Negotiate negotiate) {
		if (negotiate.isPending()) {
			changes.undoSign(negotiate);
		}
		changes.notifyPartner(user, negotiate, NegotiateUpdatedEvent.Change.CHECKLIST);
	}

	private ChecklistItem requireEditable(long negotiateId, long itemId) {
		List<ChecklistItem> items = items(negotiateId);
		ChecklistItem item = requireItem(items, itemId);
		requireUnlocked(items);
		if (checklists.hasActivePayment(itemId)) {
			throw new BusinessException(HttpStatus.CONFLICT, "CHECKLIST_ITEM_IN_PAYMENT",
					"Khoản này đang có đơn thanh toán chờ hoặc đã thanh toán nên không sửa, xóa được.");
		}
		return item;
	}

	private static ChecklistItem requireItem(List<ChecklistItem> items, long itemId) {
		return items.stream().filter(candidate -> candidate.id() == itemId).findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("mục checklist", itemId));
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

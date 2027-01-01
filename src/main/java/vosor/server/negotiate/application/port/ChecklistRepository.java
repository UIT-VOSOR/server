package vosor.server.negotiate.application.port;

import java.util.Collection;
import java.util.List;

import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.application.ChecklistContent;
import vosor.server.negotiate.application.ChecklistItem;

/** Mọi thao tác ghi cần khóa Negotiate trước. */
public interface ChecklistRepository {

	/** Theo thứ tự thêm vào trong từng Negotiate. */
	List<ChecklistItem> findByNegotiates(Collection<Long> negotiateIds);

	void add(long negotiateId, ChecklistContent content, long createdByAccountId);

	/** Mục do hệ thống sinh từ Package (UC59-BR3). */
	void addFromPackage(long negotiateId, ChecklistContent content, long packageId, @Nullable Long packageItemId);

	void update(long itemId, ChecklistContent content);

	void delete(long itemId);

	/** Bỏ đánh dấu thì xóa thời điểm nhận. */
	void updateReceived(long itemId, boolean received);

	/** Khoản có đơn {@code PENDING} hoặc {@code PAID}. */
	boolean hasActivePayment(long itemId);

}

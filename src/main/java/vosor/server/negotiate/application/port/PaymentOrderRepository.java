package vosor.server.negotiate.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import vosor.server.negotiate.application.ChecklistItem;
import vosor.server.negotiate.application.ChecklistItem.PaymentStatus;
import vosor.server.negotiate.application.PaymentOrder;

/** Mọi thao tác ghi đơn cần khóa Negotiate trước. */
public interface PaymentOrderRepository {

	Optional<PaymentOrder> find(long orderId);

	Optional<PaymentOrder> findByCode(String code);

	Optional<PaymentOrder> findPending(long checklistItemId);

	/** Tạo đơn {@code PENDING}, chụp lại thông tin người nhận tiền hiện tại của Negotiate. */
	PaymentOrder create(ChecklistItem item, String code, Instant expiresAt);

	/** Các đơn {@code PENDING} hết hạn trước {@code time}, thứ tự ngẫu nhiên để đơn lỗi không chặn đơn khác. */
	List<PaymentOrder> findPendingExpiredBefore(Instant time, int limit);

	void updateUrl(long orderId, String url);

	void updateStatus(long orderId, PaymentStatus status);

	void markPaid(long orderId, String transactionId);

	void saveCallback(@Nullable Long orderId, String rawData, boolean macValid);

}

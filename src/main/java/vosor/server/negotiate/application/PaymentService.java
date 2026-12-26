package vosor.server.negotiate.application;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.PaymentGateway;
import vosor.server.common.PaymentGateway.Callback;
import vosor.server.common.PaymentGateway.OrderState;
import vosor.server.common.PaymentGateway.Payment;
import vosor.server.common.PaymentGatewayException;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.UserRole;
import vosor.server.negotiate.ChecklistCompletedEvent;
import vosor.server.negotiate.PaymentReceivedEvent;
import vosor.server.negotiate.application.ChecklistItem.PaymentStatus;
import vosor.server.negotiate.application.port.ChecklistRepository;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.negotiate.application.port.PaymentOrderRepository;
import vosor.server.negotiate.domain.Negotiate;

/**
 * Thanh toán khoản hiện kim (UC30, BR08). Chỉ callback đúng chữ ký hoặc kết quả truy vấn cổng thanh toán mới ghi nhận đã
 * trả.
 *
 * <p>Không gọi cổng thanh toán trong giao dịch, nên lớp này tự chia giao dịch thay vì dùng {@code @Transactional}. Mọi
 * thay đổi của đơn đều khóa hàng {@code negotiates} trước.
 */
@Service
public class PaymentService {

	static final Duration TIME_TO_LIVE = Duration.ofMinutes(15);

	/** Cổng nhận đơn sau Backend vài giây nên cũng hết hạn sau; chờ thêm để không đóng đơn vẫn còn trả được. */
	static final Duration EXPIRY_GRACE = Duration.ofSeconds(30);

	private static final int RECONCILE_BATCH = 50;

	/** Lỗi nhiều đơn liên tiếp là cổng đang hỏng, để lần chạy sau. */
	private static final int MAX_FAILURES = 3;

	private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.ofPattern("yyMMdd");

	private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

	private final NegotiateAccess access;

	private final NegotiateRepository negotiates;

	private final ChecklistRepository checklists;

	private final PaymentOrderRepository orders;

	private final PaymentGateway gateway;

	private final TransactionTemplate transactions;

	private final ApplicationEventPublisher events;

	PaymentService(NegotiateAccess access, NegotiateRepository negotiates, ChecklistRepository checklists,
			PaymentOrderRepository orders, PaymentGateway gateway, TransactionTemplate transactions,
			ApplicationEventPublisher events) {
		this.access = access;
		this.negotiates = negotiates;
		this.checklists = checklists;
		this.orders = orders;
		this.gateway = gateway;
		this.transactions = transactions;
		this.events = events;
	}

	/**
	 * Tạo đơn cho khoản hiện kim, hoặc trả về đơn đang chờ còn hạn. Đơn cũ đã hết hạn mà chưa có kết quả thì truy vấn
	 * trước; hóa ra đã trả thì trả về chính đơn đó.
	 */
	public PaymentOrder pay(AuthenticatedUser user, long negotiateId, long itemId) {
		Reservation reservation = reserve(user, negotiateId, itemId);
		if (!reservation.created() && isExpired(reservation.order())) {
			PaymentOrder previous = settleExpired(reservation.order());
			if (previous.status() == PaymentStatus.PAID) {
				return previous;
			}
			reservation = reserve(user, negotiateId, itemId);
		}
		PaymentOrder order = reservation.order();
		if (reservation.created()) {
			return submit(user, order);
		}
		if (order.url() == null || !order.expiresAt().isAfter(Instant.now())) {
			throw processing();
		}
		return order;
	}

	/**
	 * Nhận callback của cổng thanh toán. Mọi callback đều được lưu, kể cả khi xử lý sau đó thất bại.
	 *
	 * @return {@code false} nếu callback không hợp lệ: sai chữ ký, không khớp đơn nào hoặc sai số tiền
	 */
	public boolean receiveCallback(String body) {
		Callback callback = gateway.readCallback(body);
		Payment payment = callback.payment();
		Optional<PaymentOrder> order = payment != null ? orders.findByCode(payment.orderCode()) : Optional.empty();
		orders.saveCallback(order.map(PaymentOrder::id).orElse(null), body, callback.authentic());
		if (payment == null || order.isEmpty()) {
			log.warn("Từ chối callback thanh toán: đúng chữ ký = {}, khớp đơn = {}", callback.authentic(),
					order.isPresent());
			return false;
		}
		return recordPayment(order.get(), payment);
	}

	/** Truy vấn các đơn đã hết hạn mà chưa có callback (UC30-BR7). */
	public void reconcileExpired() {
		int failures = 0;
		for (PaymentOrder order : orders.findPendingExpiredBefore(Instant.now().minus(EXPIRY_GRACE),
				RECONCILE_BATCH)) {
			try {
				reconcile(order);
				failures = 0;
			}
			catch (RuntimeException ex) {
				log.warn("Chưa cập nhật được đơn thanh toán {}, sẽ thử lại", order.id(), ex);
				if (++failures == MAX_FAILURES) {
					return;
				}
			}
		}
	}

	private Reservation reserve(AuthenticatedUser user, long negotiateId, long itemId) {
		return transactions.execute(status -> {
			access.lockSigned(user, negotiateId);
			ChecklistItem item = checklists.findByNegotiates(List.of(negotiateId)).stream()
					.filter(candidate -> candidate.id() == itemId).findFirst()
					.orElseThrow(() -> new ResourceNotFoundException("mục checklist", itemId));
			if (item.type() != ChecklistItem.Type.CASH) {
				throw new BusinessException(HttpStatus.BAD_REQUEST, "CHECKLIST_ITEM_NOT_CASH",
						"Chỉ thanh toán được khoản hiện kim.");
			}
			if (item.received()) {
				throw new BusinessException(HttpStatus.CONFLICT, "CHECKLIST_ITEM_PAID", "Khoản này đã được thanh toán.");
			}
			if (!negotiates.findPaymentRecipients(List.of(negotiateId)).containsKey(negotiateId)) {
				throw new BusinessException(HttpStatus.CONFLICT, "PAYMENT_RECIPIENT_MISSING",
						"Chưa có thông tin nhận tiền.");
			}
			return orders.findPending(itemId).map(order -> new Reservation(order, false))
					.orElseGet(() -> new Reservation(
							orders.create(item, newCode(), Instant.now().plus(TIME_TO_LIVE)), true));
		});
	}

	/** Không tạo được thì đơn {@code FAILED}: chưa ai thấy mã QR nên không thể đã trả (UC30-BR8). */
	private PaymentOrder submit(AuthenticatedUser user, PaymentOrder order) {
		try {
			// Nội dung gửi ra ngoài không có tên tổ chức, thông tin nhận tiền
			String url = gateway.createOrder(new PaymentGateway.NewOrder(order.code(), "sponsor-" + user.id(),
					order.amount(), "VOSOR - Khoan tai tro #" + order.checklistItemId(), TIME_TO_LIVE));
			transactions.executeWithoutResult(status -> {
				negotiates.lock(order.negotiateId());
				orders.updateUrl(order.id(), url);
			});
			return orders.find(order.id()).orElseThrow();
		}
		catch (PaymentGatewayException ex) {
			log.warn("Không tạo được đơn thanh toán {}", order.id(), ex);
			close(order, PaymentStatus.FAILED);
			// MSG 42
			throw new BusinessException(HttpStatus.BAD_GATEWAY, "PAYMENT_ORDER_FAILED",
					"Không tạo được đơn thanh toán. Vui lòng thử lại.");
		}
	}

	private PaymentOrder settleExpired(PaymentOrder order) {
		try {
			reconcile(order);
		}
		catch (PaymentGatewayException ex) {
			log.warn("Chưa truy vấn được đơn thanh toán {}", order.id(), ex);
			throw processing();
		}
		PaymentOrder settled = orders.find(order.id()).orElseThrow();
		if (settled.status() == PaymentStatus.PENDING) {
			throw processing();
		}
		return settled;
	}

	private void reconcile(PaymentOrder order) {
		OrderState state = gateway.query(order.code());
		switch (state.status()) {
			case PAID -> recordPayment(order, state.payment());
			case UNPAID, EXPIRED -> close(order, PaymentStatus.EXPIRED);
			case FAILED -> close(order, PaymentStatus.FAILED);
			case PROCESSING -> {
				// Giữ PENDING, truy vấn lại ở lần sau
			}
		}
	}

	private void close(PaymentOrder order, PaymentStatus status) {
		transactions.executeWithoutResult(transaction -> {
			negotiates.lock(order.negotiateId());
			// Callback có thể đã đến trong lúc truy vấn
			if (orders.find(order.id()).orElseThrow().status() == PaymentStatus.PENDING) {
				orders.updateStatus(order.id(), status);
			}
		});
	}

	/** Ghi nhận cả khi đơn đã đóng hoặc Negotiate đã Complete; gọi lại nhiều lần không đổi kết quả (UC30-BR4, BR5). */
	private boolean recordPayment(PaymentOrder order, Payment payment) {
		if (order.amount().compareTo(payment.amount()) != 0) {
			log.error("Đơn thanh toán {} có số tiền {} nhưng cổng báo nhận {}", order.id(), order.amount(),
					payment.amount());
			return false;
		}
		transactions.executeWithoutResult(status -> {
			Negotiate negotiate = negotiates.lock(order.negotiateId()).orElseThrow();
			PaymentOrder current = orders.find(order.id()).orElseThrow();
			if (current.status() == PaymentStatus.PAID) {
				return;
			}
			orders.markPaid(order.id(), payment.transactionId());
			boolean duplicate = !receive(negotiate, current.checklistItemId());
			events.publishEvent(new PaymentReceivedEvent(order.id(), negotiate.id(), negotiate.proposalId(),
					access.partners(UserRole.SPONSOR, List.of(negotiate)).get(negotiate.volunteerPortfolioId())
							.accountId(),
					access.partners(UserRole.VOLUNTEER, List.of(negotiate)).get(negotiate.sponsorPortfolioId())
							.accountId(),
					duplicate));
		});
		return true;
	}

	/** @return {@code false} nếu khoản đã được nhận từ trước */
	private boolean receive(Negotiate negotiate, Long itemId) {
		List<ChecklistItem> waiting = checklists.findByNegotiates(List.of(negotiate.id())).stream()
				.filter(item -> !item.received()).toList();
		if (waiting.stream().noneMatch(item -> itemId != null && item.id() == itemId)) {
			return false;
		}
		checklists.markReceived(itemId);
		if (waiting.size() == 1) {
			events.publishEvent(new ChecklistCompletedEvent(negotiate.id(), negotiate.proposalId()));
		}
		return true;
	}

	private static boolean isExpired(PaymentOrder order) {
		return order.expiresAt().plus(EXPIRY_GRACE).isBefore(Instant.now());
	}

	private static String newCode() {
		return LocalDate.now(ZONE).format(CODE_DATE) + "_" + UUID.randomUUID().toString().replace("-", "");
	}

	private static BusinessException processing() {
		return new BusinessException(HttpStatus.CONFLICT, "PAYMENT_PROCESSING",
				"Khoản này đang có đơn thanh toán được xử lý. Vui lòng thử lại sau ít phút.");
	}

	/** @param created đơn vừa tạo, chưa gửi tới cổng thanh toán */
	private record Reservation(PaymentOrder order, boolean created) {
	}

}

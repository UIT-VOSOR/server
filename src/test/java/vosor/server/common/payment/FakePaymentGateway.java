package vosor.server.common.payment;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.transaction.support.TransactionSynchronizationManager;

import vosor.server.common.PaymentGateway;
import vosor.server.common.PaymentGatewayException;

public class FakePaymentGateway implements PaymentGateway {

	private final PaymentGateway callbacks;

	private final Map<String, OrderState> states = new ConcurrentHashMap<>();

	public final List<NewOrder> created = new CopyOnWriteArrayList<>();

	/** Mọi lời gọi ra ngoài đều lỗi. */
	public volatile boolean down;

	FakePaymentGateway(PaymentGateway callbacks) {
		this.callbacks = callbacks;
	}

	@Override
	public String createOrder(NewOrder order) {
		checkCall();
		created.add(order);
		return "https://zalopay.test/" + order.orderCode();
	}

	@Override
	public OrderState query(String orderCode) {
		checkCall();
		return states.getOrDefault(orderCode, new OrderState(OrderState.Status.UNPAID, null));
	}

	@Override
	public Callback readCallback(String body) {
		return callbacks.readCallback(body);
	}

	public void setState(String orderCode, OrderState.Status status) {
		states.put(orderCode, new OrderState(status, null));
	}

	public void setPaid(String orderCode, long amount) {
		states.put(orderCode, new OrderState(OrderState.Status.PAID,
				new Payment(orderCode, BigDecimal.valueOf(amount), "q" + orderCode.substring(7))));
	}

	/** Callback như ZaloPay gửi, ký đúng key2. */
	public static String callback(String orderCode, long amount, long transactionId) {
		return callback("""
				{"app_id":2553,"app_trans_id":"%s","app_time":1,"app_user":"u","amount":%d,"embed_data":"{}",\
				"item":"[]","zp_trans_id":%d,"server_time":1,"channel":38}""".formatted(orderCode, amount,
				transactionId), 1);
	}

	static String callback(String data, int type) {
		return "{\"data\":\"%s\",\"mac\":\"%s\",\"type\":%d}".formatted(data.replace("\\", "\\\\").replace("\"", "\\\""),
				ZaloPayGateway.hmac("test-key-2", data), type);
	}

	private void checkCall() {
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			throw new IllegalStateException("Không gọi cổng thanh toán trong giao dịch");
		}
		if (down) {
			throw new PaymentGatewayException("Cổng thanh toán đang lỗi", null);
		}
	}

}

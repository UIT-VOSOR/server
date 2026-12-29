package vosor.server.common;

import java.math.BigDecimal;
import java.time.Duration;

import org.jspecify.annotations.Nullable;

/**
 * Cổng thanh toán (AD-17), chỉ môi trường thử nghiệm. Các lời gọi {@link #createOrder} và {@link #query} đi ra dịch vụ
 * ngoài, không gọi trong giao dịch CSDL.
 */
public interface PaymentGateway {

	/**
	 * Tạo đơn để người trả quét mã.
	 *
	 * @return địa chỉ dùng để sinh mã QR
	 * @throws PaymentGatewayException nếu cổng từ chối hoặc không gọi được
	 */
	String createOrder(NewOrder order);

	/**
	 * Truy vấn trạng thái đơn.
	 *
	 * @throws PaymentGatewayException nếu không có câu trả lời dứt khoát; trạng thái đơn khi đó là chưa biết
	 */
	OrderState query(String orderCode);

	/** Kiểm tra chữ ký rồi đọc callback. Không ném lỗi với nội dung sai định dạng. */
	Callback readCallback(String body);

	/**
	 * @param orderCode mã đơn duy nhất, tối đa 40 ký tự, bắt đầu bằng yymmdd (GMT+7)
	 * @param payerReference mã người trả; không chứa thông tin cá nhân
	 * @param amount số nguyên VNĐ
	 */
	record NewOrder(String orderCode, String payerReference, BigDecimal amount, String description,
			Duration timeToLive) {
	}

	/** Khoản tiền mà cổng xác nhận đã nhận. */
	record Payment(String orderCode, BigDecimal amount, String transactionId) {
	}

	/** @param payment chỉ có khi {@link Status#PAID} */
	record OrderState(Status status, @Nullable Payment payment) {

		public enum Status {

			PAID,

			/** Cổng đang xử lý; ZaloPay Sandbox cũng báo như vậy cho đơn còn hạn chưa ai trả. */
			PROCESSING,

			UNPAID,

			EXPIRED,

			FAILED

		}

	}

	/**
	 * @param authentic chữ ký đúng
	 * @param payment {@code null} nếu chữ ký sai hoặc callback không phải kết quả thanh toán đơn
	 */
	record Callback(boolean authentic, @Nullable Payment payment) {
	}

}

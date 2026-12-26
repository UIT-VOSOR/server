package vosor.server.negotiate.adapter.in.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vosor.server.common.ApiPaths;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.negotiate.application.PaymentService;

@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Thanh toán", description = "Trả khoản hiện kim qua ZaloPay Sandbox, không dùng tiền thật")
class PaymentController {

	/** Callback thật dưới 2 KB. Endpoint công khai nên phần dư bị cắt, khi đó chữ ký không còn khớp. */
	private static final int MAX_CALLBACK_BYTES = 16 * 1024;

	private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

	private final PaymentService payments;

	PaymentController(PaymentService payments) {
		this.payments = payments;
	}

	@PostMapping("/negotiates/{negotiateId}/checklist-items/{itemId}/payments")
	@PreAuthorize("hasRole('SPONSOR')")
	@Operation(summary = "Thanh toán khoản hiện kim (UC30)", description = """
			Chỉ Sponsor của Negotiate đã Signed, chỉ trên Web (cookie phiên). Khoản đang có đơn chờ còn hạn thì trả về \
			đơn đó; đơn hết hạn sau 15 phút. Web sinh mã QR từ orderUrl rồi theo dõi kết quả ở paymentStatus của GET \
			/negotiates/{negotiateId}; hai bên nhận thông báo khi thanh toán thành công. Mã lỗi: \
			CHECKLIST_ITEM_NOT_CASH (400), PAYMENT_WEB_ONLY (403), NOT_FOUND (404), NEGOTIATE_NOT_SIGNED, \
			PAYMENT_RECIPIENT_MISSING, CHECKLIST_ITEM_PAID, PAYMENT_PROCESSING (409), PAYMENT_ORDER_FAILED (502).""")
	PaymentOrderResponse pay(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable long negotiateId,
			@PathVariable long itemId,
			@Parameter(hidden = true) @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false)
			@Nullable String authorization) {
		// Mobile gửi token trong header, trình duyệt dùng cookie (BR14)
		if (authorization != null) {
			throw new BusinessException(HttpStatus.FORBIDDEN, "PAYMENT_WEB_ONLY", "Chỉ thanh toán được trên Web.");
		}
		return PaymentOrderResponse.of(payments.pay(user, negotiateId, itemId));
	}

	/** Luôn trả HTTP 200, kết quả nằm trong {@code return_code} theo đặc tả ZaloPay. */
	@PostMapping("/payments/zalopay/callback")
	@SecurityRequirements
	@Operation(summary = "Callback của ZaloPay", description = """
			Chỉ dành cho ZaloPay, xác thực bằng MAC. return_code: 1 đã ghi nhận (kể cả callback lặp), -1 không hợp lệ, \
			0 lỗi tạm thời để ZaloPay gọi lại.""")
	CallbackResponse callback(HttpServletRequest request) throws IOException {
		String body = new String(request.getInputStream().readNBytes(MAX_CALLBACK_BYTES), StandardCharsets.UTF_8);
		try {
			return payments.receiveCallback(body) ? new CallbackResponse(1, "success")
					: new CallbackResponse(-1, "invalid callback");
		}
		catch (RuntimeException ex) {
			log.error("Lỗi khi xử lý callback thanh toán", ex);
			return new CallbackResponse(0, "temporary error");
		}
	}

	record CallbackResponse(@JsonProperty("return_code") int returnCode,
			@JsonProperty("return_message") String returnMessage) {
	}

}

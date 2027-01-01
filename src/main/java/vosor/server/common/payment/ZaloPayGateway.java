package vosor.server.common.payment;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import vosor.server.common.PaymentGateway;
import vosor.server.common.PaymentGatewayException;

/**
 * ZaloPay Open API v2. Đặc tả: https://developers.zalopay.vn/v2/general/overview.html
 *
 * <p>Dev và test chạy được khi chưa có khóa: gọi tới cổng thì báo lỗi, callback nào cũng bị coi là sai chữ ký.
 */
class ZaloPayGateway implements PaymentGateway {

	private static final int SUCCESS = 1;

	private static final int UNPAID_OR_PROCESSING = 3;

	private static final int EXPIRED = -54;

	/** Lỗi của yêu cầu hoặc của hệ thống ZaloPay, không nói gì về trạng thái đơn. */
	private static final Set<Integer> INCONCLUSIVE = Set.of(-401, -402, -429, -500, -999);

	private static final int ORDER_CALLBACK = 1;

	private static final String NO_ITEMS = "[]";

	private static final String NO_EMBED_DATA = "{}";

	private final ZaloPayProperties properties;

	private final RestClient client;

	private final JsonMapper json = JsonMapper.builder().build();

	ZaloPayGateway(ZaloPayProperties properties, String baseUrl) {
		this.properties = properties;
		SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
		requests.setConnectTimeout(Duration.ofSeconds(5));
		requests.setReadTimeout(Duration.ofSeconds(10));
		this.client = RestClient.builder().baseUrl(baseUrl).requestFactory(requests).build();
	}

	@Override
	public String createOrder(NewOrder order) {
		requireConfigured();
		String amount = order.amount().toBigIntegerExact().toString();
		String appTime = Long.toString(System.currentTimeMillis());
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("app_id", properties.appId());
		form.add("app_user", order.payerReference());
		form.add("app_trans_id", order.orderCode());
		form.add("app_time", appTime);
		form.add("expire_duration_seconds", Long.toString(order.timeToLive().toSeconds()));
		form.add("amount", amount);
		form.add("item", NO_ITEMS);
		form.add("description", order.description());
		form.add("embed_data", NO_EMBED_DATA);
		if (StringUtils.hasText(properties.callbackUrl())) {
			form.add("callback_url", properties.callbackUrl());
		}
		form.add("mac", hmac(properties.key1(), String.join("|", properties.appId(), order.orderCode(),
				order.payerReference(), amount, appTime, NO_EMBED_DATA, NO_ITEMS)));
		JsonNode response = post("/create", form);
		String orderUrl = response.path("order_url").asString("");
		if (response.path("return_code").asInt(0) != SUCCESS || orderUrl.isEmpty()) {
			throw rejected("tạo đơn", response);
		}
		return orderUrl;
	}

	@Override
	public OrderState query(String orderCode) {
		requireConfigured();
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("app_id", properties.appId());
		form.add("app_trans_id", orderCode);
		form.add("mac", hmac(properties.key1(), String.join("|", properties.appId(), orderCode, properties.key1())));
		JsonNode response = post("/query", form);
		int subCode = response.path("sub_return_code").asInt(0);
		return switch (response.path("return_code").asInt(0)) {
			case SUCCESS -> new OrderState(OrderState.Status.PAID, payment(orderCode, response));
			case UNPAID_OR_PROCESSING -> new OrderState(response.path("is_processing").asBoolean(false)
					? OrderState.Status.PROCESSING : OrderState.Status.UNPAID, null);
			case 2 -> {
				if (INCONCLUSIVE.contains(subCode)) {
					throw rejected("truy vấn đơn", response);
				}
				yield new OrderState(subCode == EXPIRED ? OrderState.Status.EXPIRED : OrderState.Status.FAILED, null);
			}
			default -> throw rejected("truy vấn đơn", response);
		};
	}

	@Override
	public Callback readCallback(String body) {
		String data;
		int type;
		try {
			JsonNode callback = json.readTree(body);
			data = callback.path("data").asString("");
			type = callback.path("type").asInt(0);
			// Ký trên đúng chuỗi nhận được, không phải trên JSON đã đọc rồi ghi lại
			if (!properties.isComplete() || !MessageDigest.isEqual(bytes(hmac(properties.key2(), data)),
					bytes(callback.path("mac").asString("")))) {
				return new Callback(false, null);
			}
		}
		catch (JacksonException ex) {
			return new Callback(false, null);
		}
		return new Callback(true, type == ORDER_CALLBACK ? readPayment(data) : null);
	}

	private @Nullable Payment readPayment(String data) {
		try {
			JsonNode source = json.readTree(data);
			String orderCode = source.path("app_trans_id").asString("");
			return !orderCode.isEmpty() && source.path("app_id").asString("").equals(properties.appId())
					? payment(orderCode, source) : null;
		}
		catch (JacksonException | PaymentGatewayException ex) {
			return null;
		}
	}

	private static Payment payment(String orderCode, JsonNode source) {
		long amount = source.path("amount").asLong(0);
		String transactionId = source.path("zp_trans_id").asString("");
		if (amount <= 0 || transactionId.isEmpty()) {
			throw new PaymentGatewayException("ZaloPay trả về kết quả thanh toán thiếu dữ liệu", null);
		}
		return new Payment(orderCode, BigDecimal.valueOf(amount), transactionId);
	}

	private JsonNode post(String path, MultiValueMap<String, String> form) {
		try {
			byte[] response = client.post().uri(path).contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form)
					.retrieve().body(byte[].class);
			return json.readTree(response != null ? response : new byte[0]);
		}
		catch (RestClientException | JacksonException ex) {
			throw new PaymentGatewayException("Không gọi được ZaloPay", ex);
		}
	}

	private static PaymentGatewayException rejected(String action, JsonNode response) {
		return new PaymentGatewayException("ZaloPay không %s: return_code=%s, sub_return_code=%s, %s".formatted(action,
				response.path("return_code").asString(""), response.path("sub_return_code").asString(""),
				response.path("sub_return_message").asString("")), null);
	}

	private void requireConfigured() {
		if (!properties.isComplete()) {
			throw new PaymentGatewayException(
					"Chưa cấu hình ZaloPay: cần ZALOPAY_APP_ID, ZALOPAY_KEY1, ZALOPAY_KEY2", null);
		}
	}

	static String hmac(String key, String data) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(bytes(key), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(bytes(data)));
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static byte[] bytes(String value) {
		return value.getBytes(StandardCharsets.UTF_8);
	}

}

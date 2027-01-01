package vosor.server.negotiate.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.negotiate.application.ChecklistItem;
import vosor.server.negotiate.application.ChecklistItem.PaymentStatus;
import vosor.server.negotiate.application.PaymentOrder;
import vosor.server.negotiate.application.port.PaymentOrderRepository;

@Component
class JdbcPaymentOrderRepository implements PaymentOrderRepository {

	private static final String COLUMNS = """
			id, negotiate_id, checklist_item_id, amount, status, app_trans_id, order_url, expires_at, paid_at
			""";

	private static final String SELECT = "select " + COLUMNS + " from payment_orders ";

	private final JdbcClient jdbc;

	JdbcPaymentOrderRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<PaymentOrder> find(long orderId) {
		return jdbc.sql(SELECT + "where id = ?").param(orderId).query(JdbcPaymentOrderRepository::map).optional();
	}

	@Override
	public Optional<PaymentOrder> findByCode(String code) {
		return jdbc.sql(SELECT + "where app_trans_id = ?").param(code).query(JdbcPaymentOrderRepository::map)
				.optional();
	}

	@Override
	public Optional<PaymentOrder> findPending(long checklistItemId) {
		return jdbc.sql(SELECT + "where checklist_item_id = ? and status = 'PENDING'").param(checklistItemId)
				.query(JdbcPaymentOrderRepository::map).optional();
	}

	@Override
	public PaymentOrder create(ChecklistItem item, String code, Instant expiresAt) {
		return jdbc.sql("""
				insert into payment_orders (negotiate_id, checklist_item_id, amount, app_trans_id, recipient_snapshot,
				                            expires_at)
				select id, :itemId, :amount, :code,
				       jsonb_build_object('bankName', bank_name, 'accountNumber', bank_account_number,
				                          'accountHolderName', account_holder_name), :expiresAt
				from negotiates where id = :negotiateId
				returning
				""" + COLUMNS).param("itemId", item.id()).param("amount", item.amount()).param("code", code)
				.param("expiresAt", Timestamp.from(expiresAt)).param("negotiateId", item.negotiateId())
				.query(JdbcPaymentOrderRepository::map).single();
	}

	@Override
	public List<PaymentOrder> findPendingExpiredBefore(Instant time, int limit) {
		return jdbc.sql(SELECT + "where status = 'PENDING' and expires_at < ? order by random() limit ?")
				.params(Timestamp.from(time), limit).query(JdbcPaymentOrderRepository::map).list();
	}

	@Override
	public void updateUrl(long orderId, String url) {
		jdbc.sql("update payment_orders set order_url = ?, updated_at = now() where id = ?").params(url, orderId)
				.update();
	}

	@Override
	public void updateStatus(long orderId, PaymentStatus status) {
		jdbc.sql("""
				update payment_orders set status = cast(? as payment_order_status), updated_at = now() where id = ?
				""").params(status.name(), orderId).update();
	}

	@Override
	public void markPaid(long orderId, String transactionId) {
		jdbc.sql("""
				update payment_orders set status = 'PAID', zp_trans_id = ?, paid_at = now(), updated_at = now()
				where id = ?
				""").params(transactionId, orderId).update();
	}

	@Override
	public void saveCallback(@Nullable Long orderId, String rawData, boolean macValid) {
		// PostgreSQL không lưu được ký tự NUL
		jdbc.sql("""
				insert into payment_callbacks (payment_order_id, raw_data, mac_valid)
				values (cast(:orderId as bigint), :rawData, :macValid)
				""").param("orderId", orderId).param("rawData", rawData.replace("\0", "")).param("macValid", macValid)
				.update();
	}

	private static PaymentOrder map(ResultSet rs, int rowNum) throws SQLException {
		return new PaymentOrder(rs.getLong("id"), rs.getLong("negotiate_id"),
				rs.getObject("checklist_item_id", Long.class), rs.getBigDecimal("amount"),
				PaymentStatus.valueOf(rs.getString("status")), rs.getString("app_trans_id"),
				rs.getString("order_url"), rs.getTimestamp("expires_at").toInstant(),
				JdbcNegotiateRepository.instant(rs, "paid_at"));
	}

}

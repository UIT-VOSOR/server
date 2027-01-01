package vosor.server.negotiate.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.negotiate.application.ChecklistContent;
import vosor.server.negotiate.application.ChecklistItem;
import vosor.server.negotiate.application.ChecklistItem.Payment;
import vosor.server.negotiate.application.ChecklistItem.PaymentStatus;
import vosor.server.negotiate.application.port.ChecklistRepository;

@Component
class JdbcChecklistRepository implements ChecklistRepository {

	private final JdbcClient jdbc;

	JdbcChecklistRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<ChecklistItem> findByNegotiates(Collection<Long> negotiateIds) {
		if (negotiateIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				select i.id, i.negotiate_id, i.type, i.description, i.amount, i.quantity, i.unit, i.is_received,
				       i.received_at, o.status as payment_status, o.paid_at
				from checklist_items i
				left join lateral (
				    select status, paid_at from payment_orders where checklist_item_id = i.id
				    order by created_at desc, id desc limit 1) o on true
				where i.negotiate_id in (:ids)
				order by i.negotiate_id, i.sort_order, i.id
				""").param("ids", negotiateIds).query(JdbcChecklistRepository::map).list();
	}

	@Override
	public void add(long negotiateId, ChecklistContent content, long createdByAccountId) {
		insert(negotiateId, content, null, null, createdByAccountId);
	}

	@Override
	public void addFromPackage(long negotiateId, ChecklistContent content, long packageId,
			@Nullable Long packageItemId) {
		insert(negotiateId, content, packageId, packageItemId, null);
	}

	private void insert(long negotiateId, ChecklistContent content, @Nullable Long packageId,
			@Nullable Long packageItemId, @Nullable Long createdBy) {
		bind(jdbc.sql("""
				insert into checklist_items (negotiate_id, type, description, amount, quantity, unit,
				                             source_package_id, source_package_item_id, created_by_account_id)
				values (:negotiateId, cast(:type as checklist_item_type), :description, cast(:amount as numeric),
				        cast(:quantity as integer), :unit, cast(:packageId as bigint),
				        cast(:packageItemId as bigint), cast(:createdBy as bigint))
				"""), content).param("negotiateId", negotiateId).param("type", content.type().name())
				.param("packageId", packageId).param("packageItemId", packageItemId).param("createdBy", createdBy)
				.update();
	}

	@Override
	public void update(long itemId, ChecklistContent content) {
		bind(jdbc.sql("""
				update checklist_items set description = :description, amount = cast(:amount as numeric),
				       quantity = cast(:quantity as integer), unit = :unit, updated_at = now()
				where id = :id
				"""), content).param("id", itemId).update();
	}

	@Override
	public void delete(long itemId) {
		jdbc.sql("delete from checklist_items where id = ?").param(itemId).update();
	}

	@Override
	public void updateReceived(long itemId, boolean received) {
		jdbc.sql("""
				update checklist_items set is_received = :received, updated_at = now(),
				       received_at = case when :received then now() end
				where id = :id
				""").param("received", received).param("id", itemId).update();
	}

	@Override
	public boolean hasActivePayment(long itemId) {
		return jdbc.sql("""
				select exists (select 1 from payment_orders
				               where checklist_item_id = ? and status in ('PENDING', 'PAID'))
				""").param(itemId).query(Boolean.class).single();
	}

	private static StatementSpec bind(StatementSpec statement, ChecklistContent content) {
		return statement.param("description", content.description()).param("amount", content.amount())
				.param("quantity", content.quantity()).param("unit", content.unit());
	}

	private static ChecklistItem map(ResultSet rs, int rowNum) throws SQLException {
		String paymentStatus = rs.getString("payment_status");
		return new ChecklistItem(rs.getLong("id"), rs.getLong("negotiate_id"),
				ChecklistItem.Type.valueOf(rs.getString("type")), rs.getString("description"),
				rs.getBigDecimal("amount"), rs.getObject("quantity", Integer.class), rs.getString("unit"),
				rs.getBoolean("is_received"), JdbcNegotiateRepository.instant(rs, "received_at"),
				paymentStatus != null ? new Payment(PaymentStatus.valueOf(paymentStatus),
						JdbcNegotiateRepository.instant(rs, "paid_at")) : null);
	}

}

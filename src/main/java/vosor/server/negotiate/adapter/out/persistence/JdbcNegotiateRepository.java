package vosor.server.negotiate.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.UserRole;
import vosor.server.negotiate.CancelSource;
import vosor.server.negotiate.NegotiateDecision;
import vosor.server.negotiate.NegotiateParties;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.ChatChannel.NegotiateSummary;
import vosor.server.negotiate.application.ChecklistItem;
import vosor.server.negotiate.application.ChecklistItem.Payment;
import vosor.server.negotiate.application.ChecklistItem.PaymentStatus;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.negotiate.domain.Negotiate;
import vosor.server.negotiate.domain.NegotiateState;

@Component
class JdbcNegotiateRepository implements NegotiateRepository {

	private static final String SELECT = """
			select id, conversation_id, proposal_id, volunteer_portfolio_id, sponsor_portfolio_id, status,
			       volunteer_decision, sponsor_decision, completion_deadline, created_at, signed_at, cancelled_at,
			       cancel_source, completed_at
			from negotiates\s""";

	private final JdbcClient jdbc;

	JdbcNegotiateRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<NegotiateStatus> findStatus(long proposalId, long sponsorPortfolioId) {
		return jdbc.sql("select status from negotiates where proposal_id = ? and sponsor_portfolio_id = ?")
				.params(proposalId, sponsorPortfolioId).query(String.class).optional()
				.map(NegotiateStatus::valueOf);
	}

	@Override
	public Optional<NegotiateSummary> findByConversation(long conversationId) {
		return jdbc.sql("select id, proposal_id, status from negotiates where conversation_id = ?")
				.param(conversationId)
				.query((rs, rowNum) -> new NegotiateSummary(rs.getLong("id"), rs.getLong("proposal_id"),
						NegotiateStatus.valueOf(rs.getString("status"))))
				.optional();
	}

	@Override
	public boolean existsPendingWithProposal(long proposalId) {
		return jdbc.sql("select exists (select 1 from negotiates where proposal_id = ? and status = 'PENDING')")
				.param(proposalId).query(Boolean.class).single();
	}

	@Override
	public boolean existsPendingWithPackage(long packageId) {
		return jdbc.sql("""
				select exists (select 1 from negotiate_packages np join negotiates n on n.id = np.negotiate_id
				               where np.package_id = ? and n.status = 'PENDING')
				""").param(packageId).query(Boolean.class).single();
	}

	@Override
	public long create(NegotiateParties parties) {
		long conversationId = jdbc.sql("insert into conversations (type) values ('NEGOTIATE') returning id")
				.query(Long.class).single();
		jdbc.sql("insert into conversation_participants (conversation_id, account_id) values (?, ?), (?, ?)")
				.params(conversationId, parties.volunteerAccountId(), conversationId, parties.sponsorAccountId())
				.update();
		return jdbc.sql("""
				insert into negotiates (conversation_id, proposal_id, volunteer_portfolio_id, sponsor_portfolio_id)
				values (?, ?, ?, ?) returning id
				""")
				.params(conversationId, parties.proposalId(), parties.volunteerPortfolioId(),
						parties.sponsorPortfolioId())
				.query(Long.class).single();
	}

	@Override
	public Optional<Negotiate> find(long negotiateId) {
		return jdbc.sql(SELECT + "where id = ?").param(negotiateId).query(JdbcNegotiateRepository::map).optional();
	}

	@Override
	public Optional<Negotiate> lock(long negotiateId) {
		return jdbc.sql(SELECT + "where id = ? for update").param(negotiateId).query(JdbcNegotiateRepository::map)
				.optional();
	}

	@Override
	public CursorPage<Negotiate> findByParty(UserRole role, long portfolioId, @Nullable NegotiateStatus status,
			CursorPageRequest page) {
		Cursor after = page.after();
		StatementSpec query = jdbc.sql(SELECT + "where "
				+ (role == UserRole.VOLUNTEER ? "volunteer_portfolio_id" : "sponsor_portfolio_id") + " = :portfolioId"
				+ (status != null ? " and status = cast(:status as negotiate_status)" : "")
				+ (after != null ? " and (created_at, id) < (:afterCreatedAt, :afterId)" : "")
				+ " order by created_at desc, id desc limit :fetchSize")
				.param("portfolioId", portfolioId).param("fetchSize", page.fetchSize());
		if (status != null) {
			query = query.param("status", status.name());
		}
		if (after != null) {
			query = query.param("afterCreatedAt", after.createdAt().atOffset(ZoneOffset.UTC))
					.param("afterId", after.id());
		}
		return CursorPage.of(query.query(JdbcNegotiateRepository::map).list(), page,
				row -> new Cursor(row.createdAt(), row.id()));
	}

	@Override
	public void updateDecisions(long negotiateId, NegotiateDecision volunteer, NegotiateDecision sponsor) {
		jdbc.sql("""
				update negotiates set volunteer_decision = ?, sponsor_decision = ?, updated_at = now() where id = ?
				""").params(toColumn(volunteer), toColumn(sponsor), negotiateId).update();
	}

	@Override
	public void markCancelled(long negotiateId, CancelSource source) {
		jdbc.sql("""
				update negotiates set status = 'CANCEL', cancel_source = cast(? as cancel_source),
				       cancelled_at = now(), updated_at = now()
				where id = ?
				""").params(source.name(), negotiateId).update();
	}

	@Override
	public void updateCompletionDeadline(long negotiateId, LocalDate deadline) {
		jdbc.sql("update negotiates set completion_deadline = ?, updated_at = now() where id = ?")
				.params(deadline, negotiateId).update();
	}

	@Override
	public boolean isProposalSettled(long proposalId) {
		return jdbc.sql("""
				select count(*) filter (where status in ('SIGNED', 'COMPLETE')) > 0
				       and count(*) filter (where status = 'PENDING') = 0
				from negotiates where proposal_id = ?
				""").param(proposalId).query(Boolean.class).single();
	}

	@Override
	public Map<Long, List<Long>> findPackageIds(Collection<Long> negotiateIds) {
		Map<Long, List<Long>> packageIds = new HashMap<>();
		if (!negotiateIds.isEmpty()) {
			jdbc.sql("""
					select negotiate_id, package_id from negotiate_packages where negotiate_id in (:ids)
					order by selected_at, package_id
					""").param("ids", negotiateIds)
					.query(rs -> {
						packageIds.computeIfAbsent(rs.getLong("negotiate_id"), id -> new ArrayList<>())
								.add(rs.getLong("package_id"));
					});
		}
		return packageIds;
	}

	@Override
	public List<ChecklistItem> findChecklistItems(Collection<Long> negotiateIds) {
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
				""").param("ids", negotiateIds).query(JdbcNegotiateRepository::mapChecklistItem).list();
	}

	private static Negotiate map(ResultSet rs, int rowNum) throws SQLException {
		String cancelSource = rs.getString("cancel_source");
		return new Negotiate(rs.getLong("id"), rs.getLong("conversation_id"), rs.getLong("proposal_id"),
				rs.getLong("volunteer_portfolio_id"), rs.getLong("sponsor_portfolio_id"),
				new NegotiateState(NegotiateStatus.valueOf(rs.getString("status")),
						toDecision(rs.getInt("volunteer_decision")), toDecision(rs.getInt("sponsor_decision"))),
				rs.getObject("completion_deadline", LocalDate.class),
				rs.getObject("created_at", OffsetDateTime.class).toInstant(), instant(rs, "signed_at"),
				instant(rs, "cancelled_at"), cancelSource != null ? CancelSource.valueOf(cancelSource) : null,
				instant(rs, "completed_at"));
	}

	private static ChecklistItem mapChecklistItem(ResultSet rs, int rowNum) throws SQLException {
		String paymentStatus = rs.getString("payment_status");
		return new ChecklistItem(rs.getLong("id"), rs.getLong("negotiate_id"),
				ChecklistItem.Type.valueOf(rs.getString("type")), rs.getString("description"),
				rs.getBigDecimal("amount"), rs.getObject("quantity", Integer.class), rs.getString("unit"),
				rs.getBoolean("is_received"), instant(rs, "received_at"),
				paymentStatus != null
						? new Payment(PaymentStatus.valueOf(paymentStatus), instant(rs, "paid_at")) : null);
	}

	/** Cột {@code smallint}: -1 Hủy, 0 chưa quyết định, 1 Ký. */
	private static int toColumn(NegotiateDecision decision) {
		return switch (decision) {
			case CANCEL -> -1;
			case NONE -> 0;
			case SIGN -> 1;
		};
	}

	private static NegotiateDecision toDecision(int column) {
		return switch (column) {
			case -1 -> NegotiateDecision.CANCEL;
			case 0 -> NegotiateDecision.NONE;
			case 1 -> NegotiateDecision.SIGN;
			default -> throw new IllegalStateException("Lựa chọn không hợp lệ: " + column);
		};
	}

	private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
		OffsetDateTime time = rs.getObject(column, OffsetDateTime.class);
		return time != null ? time.toInstant() : null;
	}

}

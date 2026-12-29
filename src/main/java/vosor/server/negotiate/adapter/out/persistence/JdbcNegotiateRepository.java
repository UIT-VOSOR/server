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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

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
import vosor.server.negotiate.application.PaymentRecipient;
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
	public List<Negotiate> findAll(Collection<Long> negotiateIds) {
		if (negotiateIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql(SELECT + "where id in (:ids)").param("ids", negotiateIds)
				.query(JdbcNegotiateRepository::map).list();
	}

	@Override
	public Set<Long> findSignedIds(UserRole role, long portfolioId) {
		return jdbc.sql("select id from negotiates where status in ('SIGNED', 'COMPLETE') and "
				+ (role == UserRole.VOLUNTEER ? "volunteer_portfolio_id" : "sponsor_portfolio_id") + " = ?")
				.param(portfolioId).query(Long.class).set();
	}

	@Override
	public List<Long> findSignedIdsWithCompletedChecklist() {
		return jdbc.sql("""
				select n.id from negotiates n join checklist_items i on i.negotiate_id = n.id
				where n.status = 'SIGNED' group by n.id having bool_and(i.is_received) order by n.id
				""").query(Long.class).list();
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
	public void markSigned(long negotiateId) {
		jdbc.sql("update negotiates set status = 'SIGNED', signed_at = now(), updated_at = now() where id = ?")
				.param(negotiateId).update();
	}

	@Override
	public void markCompletedBySubmissions(long negotiateId) {
		jdbc.sql("""
				update negotiates set status = 'COMPLETE', complete_source = 'BOTH_SUBMITTED', completed_at = now(),
				       updated_at = now()
				where id = ?
				""").param(negotiateId).update();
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
	public void replacePackages(long negotiateId, Set<Long> packageIds, long selectedByAccountId) {
		Set<Long> removed = new HashSet<>(findPackageIds(List.of(negotiateId)).getOrDefault(negotiateId, List.of()));
		removed.removeAll(packageIds);
		if (!removed.isEmpty()) {
			jdbc.sql("delete from negotiate_packages where negotiate_id = :id and package_id in (:packageIds)")
					.param("id", negotiateId).param("packageIds", removed).update();
		}
		// Thứ tự cố định, để hai giao dịch khóa cùng các Package không deadlock
		for (long packageId : new TreeSet<>(packageIds)) {
			jdbc.sql("""
					insert into negotiate_packages (negotiate_id, package_id, selected_by) values (?, ?, ?)
					on conflict do nothing
					""").params(negotiateId, packageId, selectedByAccountId).update();
		}
	}

	@Override
	public Map<Long, PaymentRecipient> findPaymentRecipients(Collection<Long> negotiateIds) {
		Map<Long, PaymentRecipient> recipients = new HashMap<>();
		if (!negotiateIds.isEmpty()) {
			jdbc.sql("""
					select id, bank_name, bank_account_number, account_holder_name from negotiates
					where id in (:ids) and bank_name is not null and bank_account_number is not null
					  and account_holder_name is not null
					""").param("ids", negotiateIds)
					.query(rs -> {
						recipients.put(rs.getLong("id"), new PaymentRecipient(rs.getString("bank_name"),
								rs.getString("bank_account_number"), rs.getString("account_holder_name")));
					});
		}
		return recipients;
	}

	@Override
	public void updatePaymentRecipient(long negotiateId, PaymentRecipient recipient) {
		jdbc.sql("""
				update negotiates set bank_name = ?, bank_account_number = ?, account_holder_name = ?,
				       updated_at = now()
				where id = ?
				""").params(recipient.bankName(), recipient.accountNumber(), recipient.accountHolderName(),
				negotiateId).update();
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

	static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
		OffsetDateTime time = rs.getObject(column, OffsetDateTime.class);
		return time != null ? time.toInstant() : null;
	}

}

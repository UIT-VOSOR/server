package vosor.server.marketplace.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.marketplace.RequestDirection;
import vosor.server.marketplace.application.port.ConnectionRequestRepository;
import vosor.server.marketplace.domain.ConnectionRequest;
import vosor.server.marketplace.domain.RequestSource;

@Component
class JdbcConnectionRequestRepository implements ConnectionRequestRepository {

	private static final String SELECT = """
			select r.*, array(select rp.package_id from request_packages rp where rp.request_id = r.id
			                  order by rp.package_id) as package_ids
			from connection_requests r
			where\s""";

	private final JdbcClient jdbc;

	JdbcConnectionRequestRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public void lockPair(long proposalId, long sponsorPortfolioId) {
		jdbc.sql("select pg_advisory_xact_lock(hashtextextended(?, 0))")
				.param("connection_requests:%d:%d".formatted(proposalId, sponsorPortfolioId))
				.query((rs, rowNum) -> rowNum).list();
	}

	@Override
	public Optional<ConnectionRequest> find(long requestId) {
		return jdbc.sql(SELECT + "r.id = ?").param(requestId).query(JdbcConnectionRequestRepository::map).optional();
	}

	@Override
	public boolean exists(long proposalId, long sponsorPortfolioId, RequestDirection direction) {
		return jdbc.sql("""
				select exists (select 1 from connection_requests where proposal_id = ? and sponsor_portfolio_id = ?
				               and direction = cast(? as request_direction))
				""").params(proposalId, sponsorPortfolioId, direction.name()).query(Boolean.class).single();
	}

	@Override
	public long create(long proposalId, long sponsorPortfolioId, RequestDirection direction, RequestSource source,
			Set<Long> packageIds) {
		long requestId = jdbc.sql("""
				insert into connection_requests (proposal_id, sponsor_portfolio_id, direction, source_type,
				                                 source_post_id, source_present_session_id)
				values (:proposalId, :sponsorId, cast(:direction as request_direction),
				        cast(:sourceType as request_source_type), cast(:postId as bigint),
				        cast(:presentSessionId as bigint))
				returning id
				""")
				.param("proposalId", proposalId).param("sponsorId", sponsorPortfolioId)
				.param("direction", direction.name())
				.param("sourceType", source.postId() != null ? "POST" : "PRESENT_SESSION")
				.param("postId", source.postId()).param("presentSessionId", source.presentSessionId())
				.query(Long.class).single();
		jdbc.sql("insert into request_packages (request_id, package_id) select ?, unnest(cast(? as bigint[]))")
				.params(requestId, PostRows.array(packageIds)).update();
		return requestId;
	}

	@Override
	public void deleteUnmatched(long proposalId, long sponsorPortfolioId, RequestDirection direction) {
		jdbc.sql("""
				delete from connection_requests where proposal_id = ? and sponsor_portfolio_id = ?
				and direction = cast(? as request_direction) and negotiate_id is null
				""").params(proposalId, sponsorPortfolioId, direction.name()).update();
	}

	@Override
	public boolean deleteUnmatched(long requestId) {
		return jdbc.sql("delete from connection_requests where id = ? and negotiate_id is null").param(requestId)
				.update() == 1;
	}

	@Override
	public void markMatched(long proposalId, long sponsorPortfolioId, long negotiateId) {
		jdbc.sql("update connection_requests set negotiate_id = ? where proposal_id = ? and sponsor_portfolio_id = ?")
				.params(negotiateId, proposalId, sponsorPortfolioId).update();
	}

	@Override
	public CursorPage<ConnectionRequest> findUnmatchedByProposals(RequestDirection direction, Set<Long> proposalIds,
			CursorPageRequest page) {
		return findUnmatched("r.proposal_id = any(cast(:owner as bigint[]))", PostRows.array(proposalIds), direction,
				page);
	}

	@Override
	public CursorPage<ConnectionRequest> findUnmatchedBySponsor(RequestDirection direction, long sponsorPortfolioId,
			CursorPageRequest page) {
		return findUnmatched("r.sponsor_portfolio_id = :owner", sponsorPortfolioId, direction, page);
	}

	private CursorPage<ConnectionRequest> findUnmatched(String condition, Object owner, RequestDirection direction,
			CursorPageRequest page) {
		Cursor after = page.after();
		StatementSpec query = jdbc.sql(SELECT + condition
				+ " and r.direction = cast(:direction as request_direction) and r.negotiate_id is null"
				+ (after != null ? " and (r.created_at, r.id) < (:afterCreatedAt, :afterId)" : "")
				+ " order by r.created_at desc, r.id desc limit :fetchSize")
				.param("owner", owner).param("direction", direction.name()).param("fetchSize", page.fetchSize());
		if (after != null) {
			query = query.param("afterCreatedAt", after.createdAt().atOffset(ZoneOffset.UTC))
					.param("afterId", after.id());
		}
		List<ConnectionRequest> rows = query.query(JdbcConnectionRequestRepository::map).list();
		return CursorPage.of(rows, page, request -> new Cursor(request.createdAt(), request.id()));
	}

	private static ConnectionRequest map(ResultSet rs, int rowNum) throws SQLException {
		return new ConnectionRequest(rs.getLong("id"), RequestDirection.valueOf(rs.getString("direction")),
				rs.getLong("proposal_id"), rs.getLong("sponsor_portfolio_id"),
				new RequestSource(rs.getObject("source_post_id", Long.class),
						rs.getObject("source_present_session_id", Long.class)),
				PostRows.ids(rs, "package_ids"), rs.getObject("negotiate_id", Long.class),
				PostRows.instant(rs, "created_at"));
	}

}

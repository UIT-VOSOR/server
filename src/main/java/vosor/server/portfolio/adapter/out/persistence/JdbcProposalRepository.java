package vosor.server.portfolio.adapter.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import vosor.server.common.Cursor;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.ScaleLevel;
import vosor.server.portfolio.application.CustomField;
import vosor.server.portfolio.application.ProposalContent;
import vosor.server.portfolio.application.port.ProposalRepository;

@Component
class JdbcProposalRepository implements ProposalRepository {

	private final JdbcClient jdbc;

	JdbcProposalRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Optional<ProposalData> find(long proposalId) {
		return read(List.of(proposalId)).stream().findFirst();
	}

	@Override
	public CursorPage<ProposalData> findByOwner(long volunteerPortfolioId, CursorPageRequest page) {
		StatementSpec query = jdbc
				.sql("select p.id from proposals p where p.volunteer_portfolio_id = :owner" + CatalogRows.PAGE)
				.param("owner", volunteerPortfolioId);
		return CursorPage.of(read(CatalogRows.page(query, page).query(Long.class).list()), page,
				row -> new Cursor(row.createdAt(), row.info().id()));
	}

	/** Khóa bằng câu lệnh riêng: câu lệnh phải chờ khóa vẫn đọc bảng con theo ảnh chụp cũ. */
	@Override
	public Optional<ProposalData> lock(long proposalId) {
		jdbc.sql("select id from proposals where id = ? for update").param(proposalId).query(Long.class).optional();
		return find(proposalId);
	}

	@Override
	public long create(long volunteerPortfolioId, ProposalContent content) {
		long id = bind(jdbc.sql("""
				insert into proposals (volunteer_portfolio_id, name, description, participant_count, scale_level,
				                       location, start_date, end_date, required_budget, offered_benefits)
				values (:owner, :name, :description, cast(:participantCount as integer),
				        cast(:scaleLevel as scale_level), :location, :startDate, cast(:endDate as date),
				        cast(:requiredBudget as numeric), :offeredBenefits)
				returning id
				""").param("owner", volunteerPortfolioId), content).query(Long.class).single();
		CatalogRows.replaceFields(jdbc, "proposal", id, content.fieldIds(), content.customFields());
		return id;
	}

	@Override
	public void update(long proposalId, ProposalContent content) {
		bind(jdbc.sql("""
				update proposals set name = :name, description = :description,
				       participant_count = cast(:participantCount as integer),
				       scale_level = cast(:scaleLevel as scale_level), location = :location,
				       start_date = :startDate, end_date = cast(:endDate as date),
				       required_budget = cast(:requiredBudget as numeric), offered_benefits = :offeredBenefits,
				       updated_at = now()
				where id = :id
				""").param("id", proposalId), content).update();
		CatalogRows.replaceFields(jdbc, "proposal", proposalId, content.fieldIds(), content.customFields());
	}

	@Override
	public void updateStatus(long proposalId, OpenStatus status) {
		jdbc.sql("update proposals set status = cast(? as open_status), updated_at = now() where id = ?")
				.params(status.name(), proposalId).update();
	}

	/** Khóa ngoại của các bảng đính kèm không cascade nên CSDL từ chối nếu đã từng đính kèm (BR31). */
	@Override
	public boolean delete(long proposalId) {
		try {
			jdbc.sql("delete from proposals where id = ?").param(proposalId).update();
			return true;
		}
		catch (DataIntegrityViolationException ex) {
			return false;
		}
	}

	private static StatementSpec bind(StatementSpec statement, ProposalContent content) {
		ScaleLevel scaleLevel = content.scaleLevel();
		return statement.param("name", content.name()).param("description", content.description())
				.param("participantCount", content.participantCount())
				.param("scaleLevel", scaleLevel != null ? scaleLevel.name() : null)
				.param("location", content.location()).param("startDate", content.startDate())
				.param("endDate", content.endDate()).param("requiredBudget", content.requiredBudget())
				.param("offeredBenefits", content.offeredBenefits());
	}

	/** Mới nhất trước. */
	private List<ProposalData> read(List<Long> ids) {
		Map<Long, List<CustomField>> customFields = CatalogRows.customFields(jdbc, "proposal_custom_fields",
				"proposal_id", ids);
		return jdbc.sql(CatalogRows.SELECT_PROPOSALS
				+ "p.id = any(cast(:ids as bigint[])) order by p.created_at desc, p.id desc")
				.param("ids", CatalogRows.array(ids))
				.query((rs, rowNum) -> new ProposalData(CatalogRows.proposal(rs),
						customFields.getOrDefault(rs.getLong("id"), List.of()),
						CatalogRows.instant(rs, "created_at"), CatalogRows.instant(rs, "updated_at")))
				.list();
	}

}

package vosor.server.negotiate.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import vosor.server.negotiate.application.ContractDraft;
import vosor.server.negotiate.application.port.ContractDraftRepository;

@Component
class JdbcContractDraftRepository implements ContractDraftRepository {

	private final JdbcClient jdbc;

	JdbcContractDraftRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public List<ContractDraft> findByNegotiates(Collection<Long> negotiateIds) {
		if (negotiateIds.isEmpty()) {
			return List.of();
		}
		return jdbc.sql("""
				select negotiate_id, file_url, file_name, uploaded_by_account_id, uploaded_at from contract_drafts
				where negotiate_id in (:ids)
				""").param("ids", negotiateIds)
				.query((rs, rowNum) -> new ContractDraft(rs.getLong("negotiate_id"), rs.getString("file_url"),
						rs.getString("file_name"), rs.getLong("uploaded_by_account_id"),
						rs.getObject("uploaded_at", OffsetDateTime.class).toInstant()))
				.list();
	}

	@Override
	public Optional<String> replace(long negotiateId, String fileKey, String fileName, long uploadedByAccountId) {
		Optional<String> previous = jdbc.sql("select file_url from contract_drafts where negotiate_id = ?")
				.param(negotiateId).query(String.class).optional();
		jdbc.sql("""
				insert into contract_drafts (negotiate_id, file_url, file_name, uploaded_by_account_id)
				values (?, ?, ?, ?)
				on conflict (negotiate_id) do update
				set file_url = excluded.file_url, file_name = excluded.file_name,
				    uploaded_by_account_id = excluded.uploaded_by_account_id, uploaded_at = excluded.uploaded_at
				""").params(negotiateId, fileKey, fileName, uploadedByAccountId).update();
		return previous;
	}

}

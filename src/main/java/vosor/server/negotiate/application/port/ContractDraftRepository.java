package vosor.server.negotiate.application.port;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import vosor.server.negotiate.application.ContractDraft;

public interface ContractDraftRepository {

	List<ContractDraft> findByNegotiates(Collection<Long> negotiateIds);

	/**
	 * Thay hợp đồng hiện tại. Phải khóa Negotiate trước.
	 *
	 * @return khóa của file cũ; rỗng nếu chưa có hợp đồng
	 */
	Optional<String> replace(long negotiateId, String fileKey, String fileName, long uploadedByAccountId);

}

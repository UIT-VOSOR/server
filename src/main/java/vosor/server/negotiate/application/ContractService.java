package vosor.server.negotiate.application;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.FileCategory;
import vosor.server.common.FileStorage;
import vosor.server.common.FileStorage.UploadTicket;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.negotiate.NegotiateUpdatedEvent;
import vosor.server.negotiate.application.port.ContractDraftRepository;
import vosor.server.negotiate.domain.Negotiate;

/** Hợp đồng bản mềm không chữ ký, chỉ giữ bản mới nhất (UC54, BR27). Gọi kho file ngoài giao dịch. */
@Service
public class ContractService {

	private static final Logger log = LoggerFactory.getLogger(ContractService.class);

	private final NegotiateAccess access;

	private final ContractDraftRepository contracts;

	private final FileStorage files;

	private final TransactionTemplate transactions;

	private final ApplicationEventPublisher events;

	ContractService(NegotiateAccess access, ContractDraftRepository contracts, FileStorage files,
			TransactionTemplate transactions, ApplicationEventPublisher events) {
		this.access = access;
		this.contracts = contracts;
		this.files = files;
		this.transactions = transactions;
		this.events = events;
	}

	public UploadTicket createUpload(AuthenticatedUser user, long negotiateId, String contentType, long size) {
		NegotiateAccess.requirePending(access.require(user, negotiateId));
		return files.createUpload(FileCategory.CONTRACT, user.id(), contentType, size);
	}

	/** Lựa chọn Ký/Hủy của hai bên giữ nguyên (BR28). */
	public void replace(AuthenticatedUser user, long negotiateId, String uploadKey, String fileName) {
		NegotiateAccess.requirePending(access.require(user, negotiateId));
		String fileKey = files.confirmUpload(FileCategory.CONTRACT, user.id(), uploadKey);
		Optional<String> previous;
		try {
			previous = transactions.execute(status -> {
				// Trong lúc kiểm tra file, Negotiate có thể đã rời PENDING
				Negotiate negotiate = access.lockPending(user, negotiateId);
				events.publishEvent(new NegotiateUpdatedEvent(UUID.randomUUID(), negotiateId, negotiate.proposalId(),
						access.partnerAccountId(user, negotiate), NegotiateUpdatedEvent.Change.CONTRACT));
				return contracts.replace(negotiateId, fileKey, downloadName(fileName, fileKey), user.id());
			});
		}
		catch (RuntimeException ex) {
			deleteQuietly(fileKey);
			throw ex;
		}
		previous.ifPresent(this::deleteQuietly);
	}

	/** Cả hai bên tải được ở mọi trạng thái của Negotiate. */
	public URI createDownloadUrl(AuthenticatedUser user, long negotiateId) {
		access.require(user, negotiateId);
		ContractDraft contract = contracts.findByNegotiates(List.of(negotiateId)).stream().findFirst()
				.orElseThrow(() -> new ResourceNotFoundException("hợp đồng của Negotiate", negotiateId));
		return files.createDownloadUrl(contract.fileKey(), contract.fileName());
	}

	/** Bỏ đường dẫn, ký tự điều khiển; đuôi file luôn theo định dạng đã kiểm tra, không theo tên client gửi. */
	static String downloadName(String fileName, String fileKey) {
		String name = fileName.replaceAll("\\p{C}", "").replaceFirst("^.*[/\\\\]", "").strip();
		String extension = fileKey.substring(fileKey.lastIndexOf('.'));
		if (name.isEmpty()) {
			return "hop-dong" + extension;
		}
		return name.toLowerCase(Locale.ROOT).endsWith(extension) ? name : name + extension;
	}

	/** File thừa không ảnh hưởng người dùng, nên lỗi xóa chỉ ghi log. */
	private void deleteQuietly(String key) {
		try {
			files.delete(key);
		}
		catch (RuntimeException ex) {
			log.warn("Không xóa được hợp đồng cũ {}", key, ex);
		}
	}

}

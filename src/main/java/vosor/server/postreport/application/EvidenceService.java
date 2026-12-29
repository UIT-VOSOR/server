package vosor.server.postreport.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.FileCategory;
import vosor.server.common.FileStorage;
import vosor.server.common.FileStorage.UploadTicket;
import vosor.server.postreport.application.PostReportAccess.Opened;
import vosor.server.postreport.application.port.PostReportRepository;

/** Volunteer nộp ảnh minh chứng trả quyền lợi (UC33-BR4). Gọi kho file ngoài giao dịch. */
@Service
public class EvidenceService {

	/** Số ảnh tối đa của một Post-report (quyết định D-26). */
	public static final int MAX_IMAGES = 20;

	private static final Logger log = LoggerFactory.getLogger(EvidenceService.class);

	private final PostReportAccess access;

	private final PostReportRepository postReports;

	private final PostReportService service;

	private final FileStorage files;

	private final TransactionTemplate transactions;

	EvidenceService(PostReportAccess access, PostReportRepository postReports, PostReportService service,
			FileStorage files, TransactionTemplate transactions) {
		this.access = access;
		this.postReports = postReports;
		this.service = service;
		this.files = files;
		this.transactions = transactions;
	}

	public UploadTicket createUpload(AuthenticatedUser user, long negotiateId, String contentType, long size) {
		requireNotSubmitted(access.requireSigned(user, negotiateId));
		return files.createUpload(FileCategory.EVIDENCE, user.id(), contentType, size);
	}

	/** Nộp tất cả ảnh một lần. Có ảnh không hợp lệ thì không lưu ảnh nào. */
	public void submit(AuthenticatedUser user, long negotiateId, List<NewEvidence> uploads) {
		Set<String> uploadKeys = new HashSet<>();
		if (!uploads.stream().allMatch(upload -> uploadKeys.add(upload.key()))) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "DUPLICATE_UPLOAD",
					"Mỗi ảnh chỉ được gửi một lần.");
		}
		requireNotSubmitted(access.requireSigned(user, negotiateId));
		List<NewEvidence> confirmed = confirm(user, uploads);
		try {
			transactions.executeWithoutResult(status -> {
				// Trong lúc kiểm tra file, phần này có thể đã được nộp hoặc Negotiate đã kết thúc
				Opened opened = access.lockSigned(user, negotiateId);
				requireNotSubmitted(opened);
				postReports.addEvidences(opened.postReport().id(), confirmed);
				service.completeIfDone(opened.negotiate());
			});
		}
		catch (RuntimeException ex) {
			confirmed.forEach(image -> deleteQuietly(image.key()));
			throw ex;
		}
	}

	private static void requireNotSubmitted(Opened opened) {
		if (opened.postReport().evidenceStatus() == PartStatus.SUBMITTED) {
			throw PostReportService.alreadySubmitted();
		}
	}

	/** Mỗi ảnh cần nhiều lời gọi tới kho file, nên kiểm tra song song. */
	private List<NewEvidence> confirm(AuthenticatedUser user, List<NewEvidence> uploads) {
		List<NewEvidence> confirmed = new ArrayList<>();
		RuntimeException failure = null;
		try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
			List<CompletableFuture<NewEvidence>> tasks = uploads.stream()
					.map(upload -> CompletableFuture.supplyAsync(() -> new NewEvidence(
							files.confirmUpload(FileCategory.EVIDENCE, user.id(), upload.key()), upload.caption()),
							executor))
					.toList();
			for (CompletableFuture<NewEvidence> task : tasks) {
				try {
					confirmed.add(task.join());
				}
				catch (CompletionException ex) {
					if (failure == null) {
						failure = ex.getCause() instanceof RuntimeException cause ? cause : ex;
					}
				}
			}
		}
		if (failure != null) {
			confirmed.forEach(image -> deleteQuietly(image.key()));
			throw failure;
		}
		return confirmed;
	}

	/** File thừa không ảnh hưởng người dùng, nên lỗi xóa chỉ ghi log. */
	private void deleteQuietly(String key) {
		try {
			files.delete(key);
		}
		catch (RuntimeException ex) {
			log.warn("Không xóa được ảnh minh chứng {}", key, ex);
		}
	}

}

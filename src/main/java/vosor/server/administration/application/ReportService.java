package vosor.server.administration.application;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.AccountSanctions;
import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.account.WarningCause;
import vosor.server.administration.ReportAction;
import vosor.server.administration.ReportHandledEvent;
import vosor.server.administration.ReportStatus;
import vosor.server.administration.ReportTargetType;
import vosor.server.administration.application.port.ReportRepository;
import vosor.server.administration.domain.ReportActionPolicy;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.TextInput;
import vosor.server.common.Viewer;
import vosor.server.marketplace.ModeratedPost;
import vosor.server.marketplace.PostModeration;

/**
 * Gửi (UC43) và xử lý (UC44) báo cáo vi phạm. Biện pháp do module sở hữu dữ liệu thực hiện, trong cùng giao dịch với
 * việc đóng báo cáo.
 */
@Service
public class ReportService {

	private final ReportRepository reports;

	private final OrganizationDirectory organizations;

	private final PostModeration posts;

	private final AccountSanctions sanctions;

	private final ApplicationEventPublisher events;

	ReportService(ReportRepository reports, OrganizationDirectory organizations, PostModeration posts,
			AccountSanctions sanctions, ApplicationEventPublisher events) {
		this.reports = reports;
		this.organizations = organizations;
		this.posts = posts;
		this.sanctions = sanctions;
		this.events = events;
	}

	/** Mỗi tổ chức có tối đa một báo cáo chờ xử lý cho mỗi đối tượng (quyết định D-10). */
	@Transactional
	public ReportData submit(AuthenticatedUser reporter, ReportTargetType targetType, long targetId, String reason) {
		long reportedAccountId = switch (targetType) {
			case PORTFOLIO -> organizations.findPublic(targetId)
					.orElseThrow(() -> new ResourceNotFoundException("tổ chức", targetId)).accountId();
			case POST -> posts.requireVisible(Viewer.of(reporter), targetId);
		};
		if (reporter.isOwner(reportedAccountId)) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "CANNOT_REPORT_SELF",
					"Bạn không thể báo cáo tổ chức hoặc nội dung của chính mình.");
		}
		long reportId = reports.create(reporter.id(), targetType, targetId, reason.strip())
				.orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, "REPORT_PENDING",
						"Bạn đã gửi báo cáo về đối tượng này và báo cáo đang chờ xử lý."));
		return find(reportId);
	}

	@Transactional(readOnly = true)
	public Page<ReportDetails> search(@Nullable ReportStatus status, @Nullable ReportTargetType targetType,
			Pageable pageable) {
		Page<ReportData> found = reports.search(status, targetType, pageable);
		return new PageImpl<>(describe(found.getContent()), pageable, found.getTotalElements());
	}

	@Transactional(readOnly = true)
	public ReportDetails get(long reportId) {
		return describe(List.of(find(reportId))).getFirst();
	}

	@Transactional
	public void resolve(long reportId, long adminId, ReportResolution resolution) {
		ReportData report = lockPending(reportId);
		ModeratedPost post = report.targetType() == ReportTargetType.POST
				? posts.findIncludingDeleted(Set.of(report.targetId())).get(report.targetId()) : null;
		boolean targetDeleted = post != null && post.deleted();
		if (!resolution.isComplete()
				|| !ReportActionPolicy.allows(report.targetType(), targetDeleted, resolution.actions())) {
			throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REPORT_ACTIONS", targetDeleted
					? "Bài đăng đã bị xóa, chỉ có thể Cảnh cáo chủ bài hoặc bỏ qua báo cáo."
					: "Biện pháp xử lý không phù hợp với loại báo cáo hoặc thiếu thông tin kèm theo.");
		}
		apply(report, post, adminId, resolution);
		close(report, ReportStatus.RESOLVED, resolution.actions(), adminId, resolution.note());
	}

	@Transactional
	public void dismiss(long reportId, long adminId, @Nullable String note) {
		close(lockPending(reportId), ReportStatus.DISMISSED, Set.of(), adminId, note);
	}

	private void apply(ReportData report, @Nullable ModeratedPost post, long adminId, ReportResolution resolution) {
		if (resolution.actions().contains(ReportAction.DELETE_POST)) {
			// Đã gồm việc cảnh cáo chủ bài (UC38-BR4)
			posts.deleteViolating(report.targetId(), adminId, Objects.requireNonNull(resolution.warning()));
			return;
		}
		long accountId = post != null ? post.authorAccountId() : report.targetId();
		if (resolution.actions().contains(ReportAction.BLOCK)) {
			sanctions.block(accountId, adminId, Objects.requireNonNull(resolution.blockReason()), report.id());
			return;
		}
		sanctions.warn(accountId, adminId, Objects.requireNonNull(resolution.warning()),
				WarningCause.violationReport(report.id()));
	}

	private void close(ReportData report, ReportStatus status, Set<ReportAction> actions, long adminId,
			@Nullable String note) {
		reports.close(report.id(), status, actions, adminId, TextInput.blankToNull(note), Instant.now());
		events.publishEvent(new ReportHandledEvent(report.id(), report.reporterAccountId(), status));
	}

	private ReportData lockPending(long reportId) {
		ReportData report = reports.lock(reportId).orElseThrow(() -> notFound(reportId));
		if (report.status() != ReportStatus.PENDING) {
			throw new BusinessException(HttpStatus.CONFLICT, "REPORT_ALREADY_HANDLED", "Báo cáo này đã được xử lý.");
		}
		return report;
	}

	/** Đọc dữ liệu của module khác theo lô, để số truy vấn không tăng theo số báo cáo. */
	private List<ReportDetails> describe(List<ReportData> found) {
		Map<Long, ModeratedPost> reportedPosts = posts.findIncludingDeleted(found.stream()
				.filter(report -> report.targetType() == ReportTargetType.POST).map(ReportData::targetId)
				.collect(Collectors.toSet()));
		Collection<Long> accountIds = found.stream()
				.flatMap(report -> Stream.of(report.reporterAccountId(), reportedAccountId(report, reportedPosts)))
				.collect(Collectors.toSet());
		Map<Long, Organization> accounts = organizations.findByAccountIds(accountIds);
		Map<Long, Set<ReportAction>> actions = reports.findActions(found.stream().map(ReportData::id).toList());
		return found.stream().map(report -> {
			ModeratedPost post = report.targetType() == ReportTargetType.POST ? reportedPosts.get(report.targetId())
					: null;
			return new ReportDetails(report, accounts.get(report.reporterAccountId()),
					accounts.get(reportedAccountId(report, reportedPosts)), post != null ? post.caption() : null,
					post != null && post.deleted(), actions.getOrDefault(report.id(), Set.of()));
		}).toList();
	}

	private static long reportedAccountId(ReportData report, Map<Long, ModeratedPost> reportedPosts) {
		return switch (report.targetType()) {
			case PORTFOLIO -> report.targetId();
			case POST -> reportedPosts.get(report.targetId()).authorAccountId();
		};
	}

	private ReportData find(long reportId) {
		return reports.find(reportId).orElseThrow(() -> notFound(reportId));
	}

	private static ResourceNotFoundException notFound(long reportId) {
		return new ResourceNotFoundException("báo cáo vi phạm", reportId);
	}

}

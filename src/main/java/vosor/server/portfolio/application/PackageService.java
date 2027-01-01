package vosor.server.portfolio.application;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.CursorPage;
import vosor.server.common.CursorPageRequest;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.UserRole;
import vosor.server.portfolio.OpenStatus;
import vosor.server.portfolio.PackageInfo;
import vosor.server.portfolio.PackageUpdatedEvent;
import vosor.server.portfolio.application.port.PackageRepository;
import vosor.server.portfolio.application.port.PackageRepository.PackageData;

/**
 * Tạo, sửa, xóa Package (UC15–UC17), đổi Open/Closed (UC52) và danh sách Package ở portfolio công khai (UC06).
 *
 * <p>Mọi thao tác ghi cần người gọi là Sponsor, controller đã kiểm tra vai trò.
 */
@Service
public class PackageService {

	private final PackageRepository packages;

	private final AttachmentRules rules;

	private final OrganizationDirectory organizations;

	private final ApplicationEventPublisher events;

	PackageService(PackageRepository packages, AttachmentRules rules, OrganizationDirectory organizations,
			ApplicationEventPublisher events) {
		this.packages = packages;
		this.rules = rules;
		this.organizations = organizations;
		this.events = events;
	}

	/** Gồm cả Package đã Closed; tổ chức không phải Sponsor thì danh sách rỗng. */
	@Transactional(readOnly = true)
	public CursorPage<PackageDetails> list(long accountId, CursorPageRequest page) {
		Organization owner = organizations.findPublic(accountId)
				.orElseThrow(() -> new ResourceNotFoundException("tổ chức", accountId));
		if (owner.role() != UserRole.SPONSOR) {
			return new CursorPage<>(List.of(), null);
		}
		return packages.findByOwner(owner.portfolioId(), page).map(data -> new PackageDetails(accountId, data));
	}

	@Transactional(readOnly = true)
	public PackageDetails get(long packageId) {
		PackageData data = packages.find(packageId).orElseThrow(() -> notFound(packageId));
		long portfolioId = data.info().sponsorPortfolioId();
		return new PackageDetails(
				organizations.findBySponsorPortfolioIds(Set.of(portfolioId)).get(portfolioId).accountId(), data);
	}

	@Transactional
	public PackageDetails create(AuthenticatedUser user, PackageContent content) {
		content.requireItemsIn(Set.of());
		rules.requireFields(content.fieldIds());
		return get(packages.create(portfolioId(user), content));
	}

	@Transactional
	public PackageDetails update(AuthenticatedUser user, long packageId, PackageContent content) {
		PackageData current = lockOwn(user, packageId);
		content.requireItemsIn(
				current.info().items().stream().map(PackageInfo.Item::id).collect(Collectors.toSet()));
		rules.requireFields(content.fieldIds());
		packages.update(packageId, content);
		events.publishEvent(new PackageUpdatedEvent(packageId));
		return get(packageId);
	}

	@Transactional
	public PackageDetails changeStatus(AuthenticatedUser user, long packageId, OpenStatus status) {
		if (lockOwn(user, packageId).info().status() != status) {
			if (status == OpenStatus.CLOSED) {
				rules.requirePackageClosable(packageId);
			}
			packages.updateStatus(packageId, status);
		}
		return get(packageId);
	}

	/** Chỉ xóa được Package chưa từng được đính kèm (BR31). */
	@Transactional
	public void delete(AuthenticatedUser user, long packageId) {
		lockOwn(user, packageId);
		if (!packages.delete(packageId)) {
			throw AttachmentRules.alreadyAttached();
		}
	}

	private PackageData lockOwn(AuthenticatedUser user, long packageId) {
		PackageData item = packages.lock(packageId).orElseThrow(() -> notFound(packageId));
		if (item.info().sponsorPortfolioId() != portfolioId(user)) {
			throw new AccessDeniedException("Không sở hữu Package");
		}
		return item;
	}

	private long portfolioId(AuthenticatedUser user) {
		return organizations.findByAccountIds(Set.of(user.id())).get(user.id()).portfolioId();
	}

	private static ResourceNotFoundException notFound(long packageId) {
		return new ResourceNotFoundException("Package", packageId);
	}

}

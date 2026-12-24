package vosor.server.account.application;

import java.time.Instant;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.application.ManagedOrganizationDetails.ManagedWarning;
import vosor.server.account.application.port.ManagedOrganizationRepository;
import vosor.server.account.application.port.ManagedOrganizationRepository.WarningData;
import vosor.server.account.domain.WarningPeriod;
import vosor.server.common.ResourceNotFoundException;

/** Quản trị viên tra cứu tổ chức trước khi xử lý (UC37). */
@Service
@Transactional(readOnly = true)
public class ManagedOrganizationService {

	private final ManagedOrganizationRepository organizations;

	ManagedOrganizationService(ManagedOrganizationRepository organizations) {
		this.organizations = organizations;
	}

	public Page<ManagedOrganization> search(OrganizationCriteria criteria, Pageable pageable) {
		return organizations.search(criteria, pageable);
	}

	public ManagedOrganizationDetails get(long accountId) {
		ManagedOrganization organization = organizations.find(accountId)
				.orElseThrow(() -> new ResourceNotFoundException("tổ chức", accountId));
		Instant now = Instant.now();
		List<ManagedWarning> warnings = organizations.findWarnings(accountId).stream()
				.map(warning -> toWarning(warning, now)).toList();
		return new ManagedOrganizationDetails(organization, warnings, organizations.findBlocks(accountId));
	}

	private static ManagedWarning toWarning(WarningData data, Instant now) {
		WarningPeriod period = new WarningPeriod(data.message(), data.startedAt(), data.expiresAt(),
				data.removedAt());
		return new ManagedWarning(data.id(), data.message(), data.cause(), data.issuedBy(), data.startedAt(),
				data.expiresAt(), data.removedAt(), data.removedBy(), period.isActive(now), period.isRemovable(now));
	}

}

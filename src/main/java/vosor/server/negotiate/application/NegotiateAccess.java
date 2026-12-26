package vosor.server.negotiate.application;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.BusinessException;
import vosor.server.common.ResourceNotFoundException;
import vosor.server.common.UserRole;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.negotiate.domain.Negotiate;

/** Chỉ hai bên của Negotiate được xem và thao tác; người khác nhận 404. */
@Component
class NegotiateAccess {

	private final NegotiateRepository negotiates;

	private final OrganizationDirectory organizations;

	NegotiateAccess(NegotiateRepository negotiates, OrganizationDirectory organizations) {
		this.negotiates = negotiates;
		this.organizations = organizations;
	}

	Negotiate require(AuthenticatedUser user, long negotiateId) {
		return requireParty(user, negotiateId, negotiates.find(negotiateId));
	}

	/** Khóa Negotiate tới hết giao dịch và yêu cầu còn {@code PENDING}. */
	Negotiate lockPending(AuthenticatedUser user, long negotiateId) {
		Negotiate negotiate = requireParty(user, negotiateId, negotiates.lock(negotiateId));
		requirePending(negotiate);
		return negotiate;
	}

	/** Khóa Negotiate tới hết giao dịch và yêu cầu còn {@code PENDING} hoặc {@code SIGNED}. */
	Negotiate lockActive(AuthenticatedUser user, long negotiateId) {
		Negotiate negotiate = requireParty(user, negotiateId, negotiates.lock(negotiateId));
		if (!negotiate.state().status().isActive()) {
			throw new BusinessException(HttpStatus.CONFLICT, "NEGOTIATE_CLOSED",
					"Negotiate đã kết thúc nên không thay đổi được nữa.");
		}
		return negotiate;
	}

	/** Khóa Negotiate tới hết giao dịch và yêu cầu đang {@code SIGNED}. */
	Negotiate lockSigned(AuthenticatedUser user, long negotiateId) {
		Negotiate negotiate = requireParty(user, negotiateId, negotiates.lock(negotiateId));
		if (negotiate.state().status() != NegotiateStatus.SIGNED) {
			throw new BusinessException(HttpStatus.CONFLICT, "NEGOTIATE_NOT_SIGNED",
					"Chỉ thực hiện được khi Negotiate đang Signed.");
		}
		return negotiate;
	}

	static void requirePending(Negotiate negotiate) {
		if (!negotiate.isPending()) {
			throw new BusinessException(HttpStatus.CONFLICT, "NEGOTIATE_NOT_PENDING",
					"Chỉ thực hiện được khi Negotiate đang Pending.");
		}
	}

	long partnerAccountId(AuthenticatedUser user, Negotiate negotiate) {
		return partners(user.role(), Set.of(negotiate)).get(partnerPortfolioId(user.role(), negotiate)).accountId();
	}

	/** @return đối tác theo {@link #partnerPortfolioId} */
	Map<Long, Organization> partners(UserRole role, Collection<Negotiate> negotiates) {
		Set<Long> ids = negotiates.stream().map(negotiate -> partnerPortfolioId(role, negotiate))
				.collect(Collectors.toSet());
		return role == UserRole.VOLUNTEER ? organizations.findBySponsorPortfolioIds(ids)
				: organizations.findByVolunteerPortfolioIds(ids);
	}

	static long partnerPortfolioId(UserRole role, Negotiate negotiate) {
		return role == UserRole.VOLUNTEER ? negotiate.sponsorPortfolioId() : negotiate.volunteerPortfolioId();
	}

	long portfolioId(AuthenticatedUser user) {
		return organizations.findByAccountIds(Set.of(user.id())).get(user.id()).portfolioId();
	}

	private Negotiate requireParty(AuthenticatedUser user, long negotiateId, Optional<Negotiate> negotiate) {
		return negotiate.filter(found -> found.hasParty(user.role(), portfolioId(user)))
				.orElseThrow(() -> new ResourceNotFoundException("Negotiate", negotiateId));
	}

}

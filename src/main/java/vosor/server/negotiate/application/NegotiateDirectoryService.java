package vosor.server.negotiate.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.negotiate.NegotiateCompletion;
import vosor.server.negotiate.NegotiateDirectory;
import vosor.server.negotiate.NegotiateInfo;
import vosor.server.negotiate.NegotiateStatus;
import vosor.server.negotiate.NegotiateStatusChangedEvent;
import vosor.server.negotiate.application.port.NegotiateRepository;
import vosor.server.negotiate.domain.Negotiate;

@Service
class NegotiateDirectoryService implements NegotiateDirectory, NegotiateCompletion {

	private final NegotiateRepository negotiates;

	private final OrganizationDirectory organizations;

	private final ApplicationEventPublisher events;

	NegotiateDirectoryService(NegotiateRepository negotiates, OrganizationDirectory organizations,
			ApplicationEventPublisher events) {
		this.negotiates = negotiates;
		this.organizations = organizations;
		this.events = events;
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, NegotiateInfo> find(Collection<Long> negotiateIds) {
		return infos(negotiates.findAll(negotiateIds)).stream()
				.collect(Collectors.toMap(NegotiateInfo::id, Function.identity()));
	}

	@Override
	@Transactional(readOnly = true)
	public Set<Long> findSignedIds(Organization party) {
		return negotiates.findSignedIds(party.role(), party.portfolioId());
	}

	@Override
	@Transactional(readOnly = true)
	public List<Long> findIdsWithCompletedChecklist() {
		return negotiates.findSignedIdsWithCompletedChecklist();
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<NegotiateInfo> lock(long negotiateId) {
		return negotiates.lock(negotiateId).map(negotiate -> infos(List.of(negotiate)).getFirst());
	}

	/** Không cần kiểm tra lại BR22: Proposal đã được xét khi ký, và BR22 tính {@code COMPLETE} như {@code SIGNED}. */
	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public void completeBySubmissions(long negotiateId) {
		Negotiate negotiate = negotiates.lock(negotiateId).orElseThrow();
		NegotiateStatus next = negotiate.state().moveTo(NegotiateStatus.COMPLETE).status();
		negotiates.markCompletedBySubmissions(negotiateId);
		events.publishEvent(new NegotiateStatusChangedEvent(negotiateId, negotiate.proposalId(),
				negotiate.state().status(), next));
	}

	private List<NegotiateInfo> infos(List<Negotiate> rows) {
		Map<Long, Organization> volunteers = organizations.findByVolunteerPortfolioIds(
				rows.stream().map(Negotiate::volunteerPortfolioId).collect(Collectors.toSet()));
		Map<Long, Organization> sponsors = organizations.findBySponsorPortfolioIds(
				rows.stream().map(Negotiate::sponsorPortfolioId).collect(Collectors.toSet()));
		return rows.stream()
				.map(row -> new NegotiateInfo(row.id(), row.proposalId(),
						volunteers.get(row.volunteerPortfolioId()).accountId(),
						sponsors.get(row.sponsorPortfolioId()).accountId(), row.state().status(),
						row.completionDeadline()))
				.toList();
	}

}

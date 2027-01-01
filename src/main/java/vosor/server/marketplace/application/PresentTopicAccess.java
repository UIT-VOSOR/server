package vosor.server.marketplace.application;

import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.AuthenticatedUser;
import vosor.server.common.TopicAccess;
import vosor.server.common.Viewer;
import vosor.server.marketplace.application.port.PresentSessionRepository;
import vosor.server.marketplace.application.port.PresentSessionRepository.LiveSession;

/**
 * {@code /topic/present-sessions/{id}}: người xem được phiên đang live theo quyền xem (BR05); Khách chỉ xem được phiên
 * Công khai.
 */
@Component
class PresentTopicAccess implements TopicAccess {

	private final PresentSessionRepository sessions;

	private final OrganizationDirectory organizations;

	PresentTopicAccess(PresentSessionRepository sessions, OrganizationDirectory organizations) {
		this.sessions = sessions;
		this.organizations = organizations;
	}

	@Override
	public String topic() {
		return "present-sessions";
	}

	@Override
	public boolean canSubscribe(long presentSessionId, @Nullable AuthenticatedUser user) {
		return sessions.findLive(presentSessionId)
				.filter(session -> Viewer.of(user).canView(session.visibility(), session.ownerAccountId()))
				.filter(this::isOwnerActive)
				.isPresent();
	}

	private boolean isOwnerActive(LiveSession session) {
		Organization owner = organizations.findByAccountIds(Set.of(session.ownerAccountId()))
				.get(session.ownerAccountId());
		return owner != null && !owner.isBlocked();
	}

}

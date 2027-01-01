package vosor.server.administration.application;

import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import vosor.server.account.Organization;
import vosor.server.account.OrganizationDirectory;
import vosor.server.common.EmailMessage;
import vosor.server.common.EmailSender;
import vosor.server.portfolio.ProposalPackageCatalog;

/** Email báo ghép đôi thành công (UC19-BR6, BR39). Gọi ngoài giao dịch. */
@Service
public class MatchEmailService {

	private final OrganizationDirectory organizations;

	private final ProposalPackageCatalog catalog;

	private final EmailSender emails;

	MatchEmailService(OrganizationDirectory organizations, ProposalPackageCatalog catalog, EmailSender emails) {
		this.organizations = organizations;
		this.catalog = catalog;
		this.emails = emails;
	}

	public void send(long recipientAccountId, long partnerAccountId, long proposalId) {
		organizations.findLoginEmail(recipientAccountId).ifPresent(address -> {
			Map<Long, Organization> parties = organizations
					.findByAccountIds(Set.of(recipientAccountId, partnerAccountId));
			emails.send(new EmailMessage.MatchSucceeded(address, parties.get(recipientAccountId).name(),
					parties.get(partnerAccountId).name(),
					catalog.findProposals(Set.of(proposalId)).get(proposalId).name()));
		});
	}

}

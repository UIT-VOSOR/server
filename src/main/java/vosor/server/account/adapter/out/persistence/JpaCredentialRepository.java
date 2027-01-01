package vosor.server.account.adapter.out.persistence;

import java.util.Optional;

import org.springframework.stereotype.Component;

import vosor.server.account.application.port.CredentialRepository;

@Component
class JpaCredentialRepository implements CredentialRepository {

	private final AccountJpaRepository accounts;

	private final AdminJpaRepository admins;

	JpaCredentialRepository(AccountJpaRepository accounts, AdminJpaRepository admins) {
		this.accounts = accounts;
		this.admins = admins;
	}

	@Override
	public Optional<AccountCredential> findAccount(String email) {
		return accounts.findByEmail(email).map(account -> new AccountCredential(account.getId(),
				account.getPasswordHash(), account.getEmailVerifiedAt() != null, account.getCreatedAt()));
	}

	@Override
	public Optional<AdminCredential> findAdmin(String email) {
		return admins.findByEmail(email).map(admin -> new AdminCredential(admin.getId(), admin.getPasswordHash()));
	}

}

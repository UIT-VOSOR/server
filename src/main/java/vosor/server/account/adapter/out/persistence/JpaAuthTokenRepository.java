package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;

import vosor.server.account.application.port.AuthTokenRepository;
import vosor.server.account.domain.AuthTokenPurpose;

@Component
class JpaAuthTokenRepository implements AuthTokenRepository {

	private final AuthTokenJpaRepository tokens;

	private final AccountJpaRepository accounts;

	JpaAuthTokenRepository(AuthTokenJpaRepository tokens, AccountJpaRepository accounts) {
		this.tokens = tokens;
		this.accounts = accounts;
	}

	@Override
	public void replace(long accountId, AuthTokenPurpose purpose, String tokenHash, Instant createdAt,
			Instant expiresAt) {
		// Khóa tài khoản để hai lần phát đồng thời không để lại hai link cùng hiệu lực
		accounts.lockById(accountId).orElseThrow();
		tokens.invalidateUnused(accountId, purpose, createdAt);
		tokens.save(new AuthTokenEntity(accountId, purpose, tokenHash, createdAt, expiresAt));
	}

	@Override
	public void changeExpiry(String tokenHash, Instant expiresAt) {
		tokens.changeExpiry(tokenHash, expiresAt);
	}

	@Override
	public boolean isUsable(String tokenHash, AuthTokenPurpose purpose, Instant now) {
		return tokens.existsByTokenHashAndPurposeAndUsedAtIsNullAndExpiresAtAfter(tokenHash, purpose, now);
	}

	@Override
	public Optional<Long> consume(String tokenHash, AuthTokenPurpose purpose, Instant now) {
		return tokens.markUsed(tokenHash, purpose, now) == 1 ? Optional.of(tokens.findAccountId(tokenHash))
				: Optional.empty();
	}

}

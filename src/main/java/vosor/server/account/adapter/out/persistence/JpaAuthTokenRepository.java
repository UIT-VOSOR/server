package vosor.server.account.adapter.out.persistence;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;

import vosor.server.account.application.port.AuthTokenRepository;
import vosor.server.account.domain.AuthTokenPurpose;

@Component
class JpaAuthTokenRepository implements AuthTokenRepository {

	private final AuthTokenJpaRepository tokens;

	JpaAuthTokenRepository(AuthTokenJpaRepository tokens) {
		this.tokens = tokens;
	}

	@Override
	public void create(long accountId, AuthTokenPurpose purpose, String tokenHash, Instant createdAt,
			Instant expiresAt) {
		tokens.save(new AuthTokenEntity(accountId, purpose, tokenHash, createdAt, expiresAt));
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

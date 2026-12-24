package vosor.server.account.application;

import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import vosor.server.TestcontainersConfiguration;
import vosor.server.account.AccountFixtures;
import vosor.server.account.domain.AuthTokenPurpose;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.domain.AuthTokenPurpose.EMAIL_VERIFICATION;
import static vosor.server.account.domain.AuthTokenPurpose.PASSWORD_RESET;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AuthTokenServiceTests {

	@Autowired
	AuthTokenService tokens;

	@Autowired
	JdbcClient jdbc;

	long accountId;

	@BeforeEach
	void createAccount() {
		accountId = new AccountFixtures(jdbc).account("VOLUNTEER").id();
	}

	@Test
	void tokenIsUsableOnce() {
		String token = tokens.issue(accountId, PASSWORD_RESET);

		assertThat(tokens.consume(token, PASSWORD_RESET)).contains(accountId);
		assertThat(tokens.consume(token, PASSWORD_RESET)).isEmpty();
	}

	@Test
	void tokenIsBoundToItsPurpose() {
		String token = tokens.issue(accountId, EMAIL_VERIFICATION);

		assertThat(tokens.consume(token, PASSWORD_RESET)).isEmpty();
		assertThat(tokens.consume(token, EMAIL_VERIFICATION)).contains(accountId);
	}

	@Test
	void expiredOrUnknownTokenIsRejected() {
		String token = tokens.issue(accountId, PASSWORD_RESET);
		jdbc.sql("update auth_tokens set expires_at = now() where account_id = ?").param(accountId).update();

		assertThat(tokens.consume(token, PASSWORD_RESET)).isEmpty();
		assertThat(tokens.consume("khong-ton-tai", PASSWORD_RESET)).isEmpty();
	}

	@Test
	void newTokenInvalidatesOlderOnesOfSamePurposeOnly() {
		String other = tokens.issue(accountId, EMAIL_VERIFICATION);
		String old = tokens.issue(accountId, PASSWORD_RESET);
		String latest = tokens.issue(accountId, PASSWORD_RESET);

		assertThat(tokens.consume(old, PASSWORD_RESET)).isEmpty();
		assertThat(tokens.consume(latest, PASSWORD_RESET)).contains(accountId);
		assertThat(tokens.consume(other, EMAIL_VERIFICATION)).contains(accountId);
	}

	@Test
	void restartingLifetimeDoesNotReviveInvalidatedToken() {
		String old = tokens.issue(accountId, EMAIL_VERIFICATION);
		String latest = tokens.issue(accountId, EMAIL_VERIFICATION);
		jdbc.sql("update auth_tokens set expires_at = now() where account_id = ?").param(accountId).update();

		tokens.restartLifetime(old, EMAIL_VERIFICATION);
		tokens.restartLifetime(latest, EMAIL_VERIFICATION);

		assertThat(tokens.consume(old, EMAIL_VERIFICATION)).isEmpty();
		assertThat(tokens.consume(latest, EMAIL_VERIFICATION)).contains(accountId);
	}

	@Test
	void storesOnlyHashOfRandomToken() {
		String token = tokens.issue(accountId, PASSWORD_RESET);

		assertThat(Base64.getUrlDecoder().decode(token)).hasSizeGreaterThanOrEqualTo(16);
		assertThat(jdbc.sql("select token_hash from auth_tokens where account_id = ?").param(accountId)
				.query(String.class).single()).isNotEqualTo(token).hasSize(64);
	}

	@ParameterizedTest
	@CsvSource({ "EMAIL_VERIFICATION,15", "PASSWORD_RESET,30" })
	void lifetimeDependsOnPurpose(AuthTokenPurpose purpose, long minutes) {
		tokens.issue(accountId, purpose);

		assertThat(jdbc.sql("""
				select expires_at - created_at = make_interval(mins => ?) from auth_tokens where account_id = ?
				""").params((int) minutes, accountId).query(Boolean.class).single()).isTrue();
	}

}

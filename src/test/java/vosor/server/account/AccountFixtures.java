package vosor.server.account;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Tạo tài khoản cho test; mỗi lần một email mới nên các test không ảnh hưởng nhau. */
public final class AccountFixtures {

	public static final String PASSWORD = "matkhau123";

	/** Cost thấp cho test chạy nhanh. */
	private static final String PASSWORD_HASH = new BCryptPasswordEncoder(4).encode(PASSWORD);

	private final JdbcClient jdbc;

	public AccountFixtures(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public record Login(long id, String email) {
	}

	public Login account(String type) {
		Login login = unverifiedAccount(type);
		jdbc.sql("update accounts set email_verified_at = now() where id = ?").param(login.id()).update();
		return login;
	}

	public Login unverifiedAccount(String type) {
		String email = newEmail();
		long id = jdbc.sql("""
				insert into accounts (email, password_hash, account_type)
				values (?, ?, cast(? as account_type)) returning id
				""").params(email, PASSWORD_HASH, type).query(Long.class).single();
		jdbc.sql(type.equals("VOLUNTEER")
				? "insert into volunteer_portfolios (account_id, org_name) values (?, 'Tổ chức mẫu')"
				: "insert into sponsor_portfolios (account_id, company_name) values (?, 'Tổ chức mẫu')")
				.param(id).update();
		return new Login(id, email);
	}

	public Login admin() {
		String email = newEmail();
		return new Login(jdbc.sql("""
				insert into admins (email, password_hash, full_name) values (?, ?, 'Quản trị viên') returning id
				""").params(email, PASSWORD_HASH).query(Long.class).single(), email);
	}

	public void setStatus(long accountId, String status) {
		jdbc.sql("update accounts set status = cast(? as account_status) where id = ?").params(status, accountId)
				.update();
	}

	public void setVerified(long accountId, boolean verified) {
		jdbc.sql("update accounts set is_verified = ? where id = ?").params(verified, accountId).update();
	}

	public static String newEmail() {
		return UUID.randomUUID() + "@vosor.test";
	}

}

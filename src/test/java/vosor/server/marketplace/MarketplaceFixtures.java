package vosor.server.marketplace;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import vosor.server.account.AccountFixtures.Login;
import vosor.server.account.ApiClient;

import static org.assertj.core.api.Assertions.assertThat;

/** Tạo Proposal, Package bằng SQL và bài đăng bằng API. */
public record MarketplaceFixtures(JdbcClient jdbc, ApiClient api) {

	public long proposal(Login volunteer, String name) {
		return jdbc.sql("""
				insert into proposals (volunteer_portfolio_id, name, description, participant_count, scale_level,
				                       start_date, required_budget)
				select id, ?, 'Mô tả chương trình', 100, 'REGIONAL', date '2027-03-01', 5000000
				from volunteer_portfolios where account_id = ? returning id
				""").params(name, volunteer.id()).query(Long.class).single();
	}

	public long cashPackage(Login sponsor, String name, long amount) {
		return jdbc.sql("""
				insert into packages (sponsor_portfolio_id, name, type, cash_amount)
				select id, ?, 'CASH', ? from sponsor_portfolios where account_id = ? returning id
				""").params(name, amount, sponsor.id()).query(Long.class).single();
	}

	public long goodsPackage(Login sponsor, String name) {
		long id = jdbc.sql("""
				insert into packages (sponsor_portfolio_id, name, type)
				select id, ?, 'IN_KIND' from sponsor_portfolios where account_id = ? returning id
				""").params(name, sponsor.id()).query(Long.class).single();
		jdbc.sql("insert into package_items (package_id, name, quantity, unit) values (?, 'Nước suối', 200, 'chai')")
				.param(id).update();
		return id;
	}

	public void setStatus(String table, long id, String status) {
		jdbc.sql("update " + table + " set status = cast(? as open_status) where id = ?").params(status, id).update();
	}

	public static String postJson(String caption, String visibility, Long proposalId, Long... packageIds) {
		return """
				{"caption": "%s", "visibility": "%s", "proposalId": %s, "packageIds": %s}"""
				.formatted(caption, visibility, proposalId, List.of(packageIds));
	}

	public long post(String token, String json) {
		MvcTestResult result = api.call(HttpMethod.POST, "/posts", token, json);
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return id(result, "$.id");
	}

	public MvcTestResult apply(String token, String target, long proposalId) {
		return api.call(HttpMethod.POST, target + "/apply", token, "{\"proposalId\": %d}".formatted(proposalId));
	}

	public MvcTestResult interest(String token, String target, Long... packageIds) {
		return api.call(HttpMethod.POST, target + "/interest", token, "{\"packageIds\": [%s]}"
				.formatted(List.of(packageIds).stream().map(String::valueOf).collect(Collectors.joining(","))));
	}

	/** Ghép đôi thật qua Apply và Interest, trả về id Negotiate. */
	public long negotiate(String volunteerToken, long proposal, Login sponsor, String sponsorToken) {
		long cash = cashPackage(sponsor, "Gói vàng", 1_000_000);
		String post = "/posts/" + post(sponsorToken, postJson("S", "PUBLIC", null, cash));
		long apply = id(apply(volunteerToken, post, proposal), "$.requestId");
		return id(interest(sponsorToken, "/requests/" + apply, cash), "$.negotiateId");
	}

	public static long id(MvcTestResult result, String path) {
		return ApiClient.<Number>read(result, path).longValue();
	}

	public static List<Long> ids(MvcTestResult result, String path) {
		return ApiClient.<List<Number>>read(result, path).stream().map(Number::longValue).toList();
	}

}

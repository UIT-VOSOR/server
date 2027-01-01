package vosor.server.account;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountFixtures.Login;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;

/** Quản lý danh mục lĩnh vực (UC64, BR04). */
@AccountApiTest
class FieldManagementTests {

	static final String PATH = "/admin/fields";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	ApiClient api;

	AccountFixtures fixtures;

	Login admin;

	String adminToken;

	/** Khác nhau ở mỗi test, vì tên lĩnh vực là duy nhất. */
	String name;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		fixtures = new AccountFixtures(jdbc);
		admin = fixtures.admin();
		adminToken = api.adminToken(admin);
		name = "Lĩnh vực " + UUID.randomUUID();
	}

	@Test
	void createsUpdatesAndDeletesField() {
		long id = create(name);
		assertThat(jdbc.sql("select created_by from fields where id = ?").param(id).query(Long.class).single())
				.isEqualTo(admin.id());

		assertThat(api.call(HttpMethod.PUT, PATH + "/" + id, adminToken, json("  " + name + " mới ", " ")))
				.hasStatusOk().bodyJson()
				.hasPathSatisfying("$.name", v -> v.assertThat().isEqualTo(name + " mới"))
				.hasPathSatisfying("$.description", v -> v.assertThat().isNull());
		assertThat(ApiClient.<List<String>>read(api.call(HttpMethod.GET, "/fields", null, null),
				"$[*].name")).contains(name + " mới").doesNotContain(name);

		assertThat(delete(id)).hasStatus(HttpStatus.NO_CONTENT);
		assertProblem(delete(id), HttpStatus.NOT_FOUND, "NOT_FOUND");
		assertProblem(api.call(HttpMethod.PUT, PATH + "/" + id, adminToken, json(name, "")), HttpStatus.NOT_FOUND,
				"NOT_FOUND");
	}

	@Test
	void nameIsRequiredAndUnique() {
		create(name);
		long other = create(name + " 2");

		assertProblem(api.call(HttpMethod.POST, PATH, adminToken, json(name, "")), HttpStatus.CONFLICT,
				"FIELD_NAME_TAKEN");
		assertProblem(api.call(HttpMethod.PUT, PATH + "/" + other, adminToken, json(name, "")), HttpStatus.CONFLICT,
				"FIELD_NAME_TAKEN");
		// Chỉ đổi mô tả, giữ tên
		assertThat(api.call(HttpMethod.PUT, PATH + "/" + other, adminToken, json(name + " 2", "Mô tả"))).hasStatusOk();
		assertProblem(api.call(HttpMethod.POST, PATH, adminToken, json(" ", "")), HttpStatus.BAD_REQUEST,
				"VALIDATION_FAILED");
		assertProblem(api.call(HttpMethod.POST, PATH, adminToken, json("a".repeat(256), "")), HttpStatus.BAD_REQUEST,
				"VALIDATION_FAILED");
	}

	@Test
	void usedFieldIsCountedAndCannotBeDeleted() {
		long byAccount = create(name + " A");
		long byProposal = create(name + " B");
		long byPackage = create(name + " C");
		Login volunteer = fixtures.account("VOLUNTEER");
		Login sponsor = fixtures.account("SPONSOR");
		jdbc.sql("insert into account_fields (account_id, field_id) values (?, ?)").params(volunteer.id(), byAccount)
				.update();
		jdbc.sql("""
				with p as (insert into proposals (volunteer_portfolio_id, name, start_date)
				           select id, 'Chương trình', date '2027-03-01' from volunteer_portfolios where account_id = ?
				           returning id)
				insert into proposal_fields (proposal_id, field_id) select id, ? from p
				""").params(volunteer.id(), byProposal).update();
		jdbc.sql("""
				with p as (insert into packages (sponsor_portfolio_id, name, type)
				           select id, 'Gói', 'IN_KIND' from sponsor_portfolios where account_id = ? returning id)
				insert into package_fields (package_id, field_id) select id, ? from p
				""").params(sponsor.id(), byPackage).update();

		assertUsage(byAccount, 1, 0, 0);
		assertUsage(byProposal, 0, 1, 0);
		assertUsage(byPackage, 0, 0, 1);
		for (long id : new long[] { byAccount, byProposal, byPackage }) {
			assertProblem(delete(id), HttpStatus.CONFLICT, "FIELD_IN_USE");
		}
	}

	@Test
	void onlyAdminsManageFields() {
		String token = api.token(fixtures.account("SPONSOR"));

		assertProblem(api.call(HttpMethod.GET, PATH, token, null), HttpStatus.FORBIDDEN, "FORBIDDEN");
		assertProblem(api.call(HttpMethod.POST, PATH, token, json(name, "")), HttpStatus.FORBIDDEN, "FORBIDDEN");
	}

	private void assertUsage(long id, int organizations, int proposals, int packages) {
		MvcTestResult result = api.call(HttpMethod.GET, PATH, adminToken, null);
		String field = "$[?(@.id == %d)]".formatted(id);
		assertThat(ApiClient.<List<Integer>>read(result, field + ".organizationCount"))
				.containsExactly(organizations);
		assertThat(ApiClient.<List<Integer>>read(result, field + ".proposalCount"))
				.containsExactly(proposals);
		assertThat(ApiClient.<List<Integer>>read(result, field + ".packageCount"))
				.containsExactly(packages);
	}

	private long create(String fieldName) {
		MvcTestResult result = api.call(HttpMethod.POST, PATH, adminToken, json(fieldName, "Mô tả"));
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return ApiClient.<Number>read(result, "$.id").longValue();
	}

	private MvcTestResult delete(long id) {
		return api.call(HttpMethod.DELETE, PATH + "/" + id, adminToken, null);
	}

	private static String json(String fieldName, String description) {
		return "{\"name\": \"%s\", \"description\": \"%s\"}".formatted(fieldName, description);
	}

}

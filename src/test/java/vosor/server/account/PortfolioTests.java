package vosor.server.account;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

import vosor.server.account.AccountFixtures.Login;
import vosor.server.common.FileStorage.UploadTicket;
import vosor.server.common.storage.InMemoryObjectStore;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.account.ApiClient.assertProblem;
import static vosor.server.account.ApiClient.read;

/** Cập nhật (UC04) và xem (UC06) portfolio. */
@AccountApiTest
class PortfolioTests {

	static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0 };

	static final String MINE = "/me/portfolio";

	@Autowired
	WebApplicationContext context;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	InMemoryObjectStore store;

	ApiClient api;

	AccountFixtures fixtures;

	Login volunteer;

	Login sponsor;

	@BeforeEach
	void setUp() {
		api = new ApiClient(context);
		fixtures = new AccountFixtures(jdbc);
		volunteer = fixtures.account("VOLUNTEER");
		sponsor = fixtures.account("SPONSOR");
	}

	@Nested
	class Updating {

		@Test
		void volunteerUpdateIsPublicAndKeepsVerified() {
			fixtures.setVerified(volunteer.id(), true);

			assertThat(put("/volunteer", volunteer, """
					{"name": " CLB Xanh ", "contactPhone": "0900000000", "contactEmail": "lienhe@clb.vn",
					 "description": "Giới thiệu", "foundedYear": 2015, "university": "UIT", "faculty": " ",
					 "fieldIds": [%d, %d]}
					""".formatted(fieldId("Thể thao"), fieldId("Học thuật")))).hasStatusOk();

			MvcTestResult result = view(volunteer);
			assertThat(result).hasStatusOk().bodyJson()
					.hasPathSatisfying("$.name", v -> v.assertThat().isEqualTo("CLB Xanh"))
					.hasPathSatisfying("$.organizationType", v -> v.assertThat().isEqualTo("VOLUNTEER"))
					.hasPathSatisfying("$.contactEmail", v -> v.assertThat().isEqualTo("lienhe@clb.vn"))
					.hasPathSatisfying("$.volunteer.foundedYear", v -> v.assertThat().isEqualTo(2015))
					.hasPathSatisfying("$.volunteer.faculty", v -> v.assertThat().isNull())
					.hasPathSatisfying("$.sponsor", v -> v.assertThat().isNull())
					.hasPathSatisfying("$.verified", v -> v.assertThat().isEqualTo(true))
					.hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("NORMAL"));
			assertThat(ApiClient.<List<String>>read(result, "$.fields[*].name"))
					.containsExactlyInAnyOrder("Thể thao", "Học thuật");
		}

		@Test
		void updateReplacesFields() {
			put("/sponsor", sponsor, sponsorJson("", fieldId("Thể thao")));
			put("/sponsor", sponsor, sponsorJson("", fieldId("Học thuật")));

			assertThat(ApiClient.<List<String>>read(view(sponsor), "$.fields[*].name")).containsExactly("Học thuật");
		}

		@Test
		void taxCodeIsUniqueButMayBeBlank() {
			Login other = fixtures.account("SPONSOR");
			String taxCode = "T" + sponsor.id();
			long field = fieldId("Thể thao");
			assertThat(put("/sponsor", sponsor, sponsorJson(taxCode, field))).hasStatusOk();
			assertThat(put("/sponsor", sponsor, sponsorJson(taxCode, field))).hasStatusOk();

			assertProblem(put("/sponsor", other, sponsorJson(" " + taxCode + " ", field)), HttpStatus.CONFLICT,
					"TAX_CODE_TAKEN");
			assertThat(put("/sponsor", other, sponsorJson("", field))).hasStatusOk();
			assertThat(put("/sponsor", sponsor, sponsorJson(" ", field))).hasStatusOk();
		}

		@Test
		void fieldsMustComeFromCatalog() {
			assertProblem(put("/sponsor", sponsor, sponsorJson("", 999_999)), HttpStatus.BAD_REQUEST,
					"FIELD_NOT_FOUND");
			assertProblem(put("/sponsor", sponsor, "{\"name\": \"Công ty\", \"fieldIds\": []}"),
					HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
		}

		@ParameterizedTest
		@CsvSource(delimiter = '|', value = {
				"name          | \"\"",
				"contactEmail  | \"khong-phai-email\"",
				"contactPhone  | \"012345678901234567890\"",
				"foundedYear   | 40000" })
		void invalidValuesAreRejectedPerField(String field, String value) {
			String json = "{\"name\": \"CLB\", \"fieldIds\": [1], \"%s\": %s}".formatted(field, value);

			MvcTestResult result = put("/volunteer", volunteer, json);

			assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
			assertThat(ApiClient.<String>read(result, "$.errors[0].field")).isEqualTo(field);
		}

		@Test
		void onlyMatchingActiveOrganizationCanUpdate() {
			String json = sponsorJson("", fieldId("Thể thao"));
			assertProblem(put("/sponsor", volunteer, json), HttpStatus.FORBIDDEN, "FORBIDDEN");
			assertProblem(api.call(HttpMethod.PUT, MINE + "/sponsor", null, json), HttpStatus.UNAUTHORIZED,
					"UNAUTHORIZED");
			assertProblem(api.call(HttpMethod.GET, MINE, api.adminToken(fixtures.admin()), null), HttpStatus.FORBIDDEN,
					"FORBIDDEN");

			fixtures.setStatus(sponsor.id(), "BLOCKED");
			assertProblem(put("/sponsor", sponsor, json), HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED");
		}

	}

	@Nested
	class Logo {

		@Test
		void replacingLogoDeletesOldFile() {
			String first = uploadLogo(sponsor);
			assertThat(changeLogo(sponsor, first)).hasStatusOk();
			String firstKey = logoKey(sponsor);
			assertThat(ApiClient.<String>read(view(sponsor), "$.logoUrl")).contains(firstKey).contains("expires=300");

			assertThat(changeLogo(sponsor, uploadLogo(sponsor))).hasStatusOk();

			assertThat(logoKey(sponsor)).isNotEqualTo(firstKey);
			assertThat(store.contains(firstKey)).isFalse();
			assertThat(store.contains(logoKey(sponsor))).isTrue();
		}

		@Test
		void updatingInformationKeepsLogoAndDeletingRemovesIt() {
			changeLogo(sponsor, uploadLogo(sponsor));
			String key = logoKey(sponsor);
			put("/sponsor", sponsor, sponsorJson("", fieldId("Thể thao")));
			assertThat(logoKey(sponsor)).isEqualTo(key);

			assertThat(api.call(HttpMethod.DELETE, MINE + "/logo", api.token(sponsor), null))
					.hasStatus(HttpStatus.NO_CONTENT);

			assertThat(store.contains(key)).isFalse();
			assertThat(view(sponsor)).bodyJson().hasPathSatisfying("$.logoUrl", v -> v.assertThat().isNull());
		}

		@Test
		void rejectsWrongTypeSizeAndForeignUpload() {
			assertProblem(requestUpload(sponsor, "image/gif", 10), HttpStatus.BAD_REQUEST, "INVALID_FILE");
			assertProblem(requestUpload(sponsor, "image/png", 5 * 1024 * 1024 + 1), HttpStatus.BAD_REQUEST,
					"INVALID_FILE");
			assertProblem(changeLogo(sponsor, uploadLogo(volunteer)), HttpStatus.BAD_REQUEST, "UPLOAD_NOT_FOUND");
		}

	}

	@Nested
	class Viewing {

		@Test
		void showsWarningHistoryNewestFirst() {
			long admin = fixtures.admin().id();
			insertWarning(admin, "Hết hạn", "30 days", "20 days", null);
			insertWarning(admin, "Đã gỡ", "15 days", "-15 days", "5 days");
			insertWarning(admin, "Đang hiệu lực", "1 day", "-10 days", null);
			fixtures.setStatus(volunteer.id(), "WARNED");

			MvcTestResult result = view(volunteer);

			assertThat(ApiClient.<List<String>>read(result, "$.warnings[*].message"))
					.containsExactly("Đang hiệu lực", "Đã gỡ", "Hết hạn");
			assertThat(ApiClient.<List<Boolean>>read(result, "$.warnings[*].active"))
					.containsExactly(true, false, false);
			assertThat(java.time.Instant.parse(read(result, "$.warnings[1].endsAt")))
					.isBefore(java.time.Instant.now());
			assertThat(ApiClient.<String>read(result, "$.status")).isEqualTo("WARNED");
		}

		@Test
		void blockedAccountStaysVisibleEvenToItself() {
			String token = api.token(sponsor);
			fixtures.setStatus(sponsor.id(), "BLOCKED");

			assertThat(api.call(HttpMethod.GET, "/organizations/" + sponsor.id(), token, null)).hasStatusOk()
					.bodyJson().hasPathSatisfying("$.status", v -> v.assertThat().isEqualTo("BLOCKED"));
		}

		/** Quyết định 24/12/2026 (#25). */
		@Test
		void unverifiedEmailAndUnknownAccountLookTheSame() {
			assertProblem(view(fixtures.unverifiedAccount("SPONSOR")), HttpStatus.NOT_FOUND, "NOT_FOUND");
			assertProblem(view(new Login(999_999, "")), HttpStatus.NOT_FOUND, "NOT_FOUND");
		}

		@Test
		void guestCanListFields() {
			assertThat(ApiClient.<List<String>>read(api.call(HttpMethod.GET, "/fields", null, null), "$[*].name"))
					.contains("Tình nguyện", "Học thuật", "Nghệ thuật", "Thể thao");
		}

	}

	private MvcTestResult view(Login account) {
		return api.call(HttpMethod.GET, "/organizations/" + account.id(), null, null);
	}

	private MvcTestResult put(String path, Login account, String json) {
		return api.call(HttpMethod.PUT, MINE + path, api.token(account), json);
	}

	private static String sponsorJson(String taxCode, long fieldId) {
		return "{\"name\": \"Công ty\", \"taxCode\": \"%s\", \"fieldIds\": [%d]}".formatted(taxCode, fieldId);
	}

	private long fieldId(String name) {
		return jdbc.sql("select id from fields where name = ?").param(name).query(Long.class).single();
	}

	private MvcTestResult requestUpload(Login account, String contentType, long size) {
		return api.call(HttpMethod.POST, MINE + "/logo-uploads", api.token(account),
				"{\"contentType\": \"%s\", \"size\": %d}".formatted(contentType, size));
	}

	private String uploadLogo(Login account) {
		String key = read(requestUpload(account, "image/png", PNG.length), "$.uploadKey");
		store.upload(new UploadTicket(key, java.net.URI.create("https://storage.test"), "image/png",
				java.time.Instant.now()), PNG);
		return key;
	}

	private MvcTestResult changeLogo(Login account, String uploadKey) {
		return put("/logo", account, "{\"uploadKey\": \"%s\"}".formatted(uploadKey));
	}

	private String logoKey(Login account) {
		return jdbc.sql("select logo_url from sponsor_portfolios where account_id = ?").param(account.id())
				.query(String.class).single();
	}

	/** Các mốc là khoảng thời gian trước hiện tại; số âm là trong tương lai. */
	private void insertWarning(long adminId, String message, String started, String expires, String removed) {
		jdbc.sql("""
				insert into warnings (account_id, admin_id, message, started_at, expires_at, removed_at)
				values (?, ?, ?, now() - cast(? as interval), now() - cast(? as interval),
					now() - cast(? as interval))
				""").params(volunteer.id(), adminId, message, started, expires, removed).update();
	}

}

package vosor.server;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kiểm tra schema do migration Flyway dựng ra khớp với ERD: đủ bảng, enum, dữ liệu mẫu và các ràng buộc
 * (CHECK, unique index một phần, khóa ngoại tới lĩnh vực).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class SchemaMigrationTests {

	@Autowired
	JdbcClient jdbc;

	@Test
	void createsAllTablesFromErd() {
		List<String> tables = jdbc.sql("""
				select table_name from information_schema.tables
				where table_schema = 'public' and table_type = 'BASE TABLE'
				""").query(String.class).list();

		assertThat(tables).containsExactlyInAnyOrder(
				// account (Portfolio_Account)
				"admins", "accounts", "auth_tokens", "login_sessions", "volunteer_portfolios", "sponsor_portfolios", "fields",
				"account_fields", "verification_requests", "verification_revocations", "warnings", "account_blocks",
				// portfolio (Portfolio_Proposal_Package)
				"proposals", "proposal_fields", "proposal_custom_fields", "packages", "package_items",
				"package_fields", "package_custom_fields",
				// marketplace (Marketplace_Post_Present)
				"posts", "post_packages", "post_search", "present_sessions", "present_session_packages", "comments",
				"comment_reports", "connection_requests", "request_packages",
				// negotiate (Negotiate_Chat)
				"conversations", "conversation_participants", "messages", "negotiates", "negotiate_packages",
				"contract_drafts", "checklist_items", "payment_orders", "payment_callbacks",
				// postreport (Negotiate_Post_Report)
				"post_reports", "review_forms", "review_questions", "review_submissions", "review_answers",
				"post_report_evidences",
				// administration (Admin_Notification)
				"violation_reports", "report_actions", "notifications",
				// hạ tầng
				"event_publication", "flyway_schema_history");
	}

	@Test
	void createsAllEnumTypesFromErd() {
		List<String> enums = jdbc.sql("select typname from pg_type where typtype = 'e'")
				.query(String.class).list();

		assertThat(enums).containsExactlyInAnyOrder(
				"account_type", "account_status", "auth_token_purpose", "warning_reason", "verification_status",
				"scale_level", "package_type", "open_status", "visibility", "present_status", "present_end_reason",
				"request_direction", "request_source_type", "conversation_type", "negotiate_status",
				"cancel_source", "complete_source", "checklist_item_type", "payment_order_status", "question_type",
				"report_target_type", "report_status", "report_action_type", "notification_type");
	}

	@Test
	void seedsInitialFieldsForDevAndTest() {
		assertThat(jdbc.sql("select name from fields").query(String.class).list())
				.containsExactlyInAnyOrder("Tình nguyện", "Học thuật", "Nghệ thuật", "Thể thao");
	}

	@Test
	void rejectsDeletingFieldInUse() {
		long fieldId = jdbc.sql("select id from fields where name = 'Thể thao'").query(Long.class).single();
		jdbc.sql("insert into account_fields (account_id, field_id) values (?, ?)")
				.params(insertAccount("VOLUNTEER"), fieldId).update();

		assertViolates("delete from fields where id = " + fieldId, "account_fields_field_id_fkey");
	}

	@Test
	void allowsDeletingUnusedField() {
		assertThat(jdbc.sql("delete from fields where name = 'Nghệ thuật'").update()).isEqualTo(1);
	}

	@Test
	void rejectsProposalEndingBeforeItStarts() {
		assertViolates("""
				insert into proposals (volunteer_portfolio_id, name, start_date, end_date)
				values (%d, 'Chương trình', date '2027-03-10', date '2027-03-09')
				""".formatted(insertVolunteerPortfolio()), "proposals_date_range_chk");
	}

	@Test
	void rejectsCashPackageWithoutAmount() {
		assertViolates("""
				insert into packages (sponsor_portfolio_id, name, type) values (%d, 'Gói', 'CASH')
				""".formatted(insertSponsorPortfolio()), "packages_cash_amount_chk");
	}

	@Test
	void rejectsWarningShorterThanSevenDays() {
		assertViolates("""
				insert into warnings (account_id, admin_id, message, started_at, expires_at)
				values (%d, %d, 'Cảnh cáo', timestamptz '2027-03-01 00:00Z', timestamptz '2027-03-07 23:59Z')
				""".formatted(insertAccount("VOLUNTEER"), insertAdmin()), "warnings_duration_chk");
	}

	@Test
	void rejectsWarningWhoseReferenceDoesNotMatchReason() {
		assertViolates("""
				insert into warnings (account_id, admin_id, message, expires_at, reason)
				values (%d, %d, 'Cảnh cáo', now() + interval '7 days', 'POST_DELETED')
				""".formatted(insertAccount("VOLUNTEER"), insertAdmin()), "warnings_reason_ref_chk");
	}

	@Test
	void rejectsEndedPresentSessionWithoutEndReason() {
		assertViolates("""
				insert into present_sessions (owner_account_id, caption, live_input_id, status)
				values (%d, 'Present', 'live-1', 'ENDED')
				""".formatted(insertAccount("SPONSOR")), "present_sessions_end_reason_chk");
	}

	@Test
	void rejectsCommentWithoutTarget() {
		assertViolates("""
				insert into comments (account_id, content) values (%d, 'Bình luận')
				""".formatted(insertAccount("SPONSOR")), "comments_target_chk");
	}

	@Test
	void rejectsConnectionRequestWithMismatchedSource() {
		long sponsorPortfolioId = insertSponsorPortfolio();
		long proposalId = insertProposal(insertVolunteerPortfolio());
		long postId = jdbc.sql("insert into posts (author_account_id, caption) values (?, 'Bài') returning id")
				.param(insertAccount("SPONSOR")).query(Long.class).single();

		assertViolates("""
				insert into connection_requests (direction, proposal_id, sponsor_portfolio_id, source_type, source_post_id)
				values ('INTEREST', %d, %d, 'PRESENT_SESSION', %d)
				""".formatted(proposalId, sponsorPortfolioId, postId), "connection_requests_source_chk");
	}

	@Test
	void rejectsInvalidNegotiateDecision() {
		assertViolates("update negotiates set sponsor_decision = 2 where id = " + insertNegotiate(),
				"negotiates_decision_chk");
	}

	@Test
	void rejectsChecklistAmountOverLimit() {
		assertViolates("""
				insert into checklist_items (negotiate_id, type, description, amount)
				values (%d, 'CASH', 'Tiền mặt', 200000001)
				""".formatted(insertNegotiate()), "checklist_items_amount_chk");
	}

	@Test
	void keepsChecklistItemWhenSourcePackageItemIsDeleted() {
		long packageId = jdbc.sql("""
				insert into packages (sponsor_portfolio_id, name, type) values (?, 'Gói', 'IN_KIND') returning id
				""").param(insertSponsorPortfolio()).query(Long.class).single();
		long packageItemId = jdbc.sql("""
				insert into package_items (package_id, name, quantity) values (?, 'Áo', 5) returning id
				""").param(packageId).query(Long.class).single();
		long checklistItemId = jdbc.sql("""
				insert into checklist_items (negotiate_id, type, description, quantity, source_package_id,
				    source_package_item_id)
				values (?, 'IN_KIND', 'Áo', 5, ?, ?) returning id
				""").params(insertNegotiate(), packageId, packageItemId).query(Long.class).single();

		jdbc.sql("delete from package_items where id = ?").param(packageItemId).update();

		assertThat(jdbc.sql("""
				select count(*) from checklist_items
				where id = ? and source_package_item_id is null and source_package_id = ? and quantity = 5
				""").params(checklistItemId, packageId).query(Long.class).single()).isEqualTo(1);
	}

	@Test
	void rejectsSecondPendingPaymentOrderForSameItem() {
		long negotiateId = insertNegotiate();
		long itemId = jdbc.sql("""
				insert into checklist_items (negotiate_id, type, description, amount)
				values (?, 'CASH', 'Tiền mặt', 1000000) returning id
				""").param(negotiateId).query(Long.class).single();
		insertPaymentOrder(negotiateId, itemId, "EXPIRED");
		insertPaymentOrder(negotiateId, itemId, "PENDING");

		assertThatThrownBy(() -> insertPaymentOrder(negotiateId, itemId, "PENDING"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("payment_orders_one_pending_per_item_uk");
	}

	@Test
	void rejectsStarValueOutOfRange() {
		assertViolates("""
				insert into review_answers (review_submission_id, review_question_id, star_value) values (0, 0, 6)
				""", "review_answers_star_value_chk");
	}

	@Test
	void rejectsViolationReportWithMismatchedTarget() {
		assertViolates("""
				insert into violation_reports (reporter_account_id, target_type, target_account_id, reason)
				values (%d, 'POST', %d, 'Lý do')
				""".formatted(insertAccount("SPONSOR"), insertAccount("VOLUNTEER")), "violation_reports_target_chk");
	}

	@Test
	void rejectsSecondPendingVerificationRequest() {
		String insert = "insert into verification_requests (account_id) values (%d)".formatted(insertAccount("SPONSOR"));
		jdbc.sql(insert).update();

		assertViolates(insert, "verification_requests_one_pending_uk");
	}

	@Test
	void rejectsDeniedVerificationRequestWithoutReason() {
		assertViolates("""
				insert into verification_requests (account_id, status, reviewed_by, reviewed_at)
				values (%d, 'DENIED', %d, now())
				""".formatted(insertAccount("SPONSOR"), insertAdmin()), "verification_requests_deny_reason_chk");
	}

	@Test
	void rejectsLoginSessionWithoutExactlyOneOwner() {
		assertViolates("insert into login_sessions (expires_at) values (now())", "login_sessions_owner_chk");
	}

	@Test
	void rejectsLoginSessionWithTwoOwners() {
		assertViolates("insert into login_sessions (account_id, admin_id, expires_at) values (%d, %d, now())"
				.formatted(insertAccount("SPONSOR"), insertAdmin()), "login_sessions_owner_chk");
	}

	private void assertViolates(String sql, String constraintName) {
		assertThatThrownBy(() -> jdbc.sql(sql).update())
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining(constraintName);
	}

	private long insertAdmin() {
		return jdbc.sql("""
				insert into admins (email, password_hash, full_name)
				values (gen_random_uuid() || '@vosor.test', 'hash', 'Quản trị viên') returning id
				""").query(Long.class).single();
	}

	private long insertAccount(String accountType) {
		return jdbc.sql("""
				insert into accounts (email, password_hash, account_type)
				values (gen_random_uuid() || '@vosor.test', 'hash', cast(? as account_type)) returning id
				""").param(accountType).query(Long.class).single();
	}

	private long insertVolunteerPortfolio() {
		return jdbc.sql("insert into volunteer_portfolios (account_id, org_name) values (?, 'CLB') returning id")
				.param(insertAccount("VOLUNTEER")).query(Long.class).single();
	}

	private long insertSponsorPortfolio() {
		return jdbc.sql("insert into sponsor_portfolios (account_id, company_name) values (?, 'Công ty') returning id")
				.param(insertAccount("SPONSOR")).query(Long.class).single();
	}

	private long insertProposal(long volunteerPortfolioId) {
		return jdbc.sql("""
				insert into proposals (volunteer_portfolio_id, name, start_date)
				values (?, 'Chương trình', date '2027-03-10') returning id
				""").param(volunteerPortfolioId).query(Long.class).single();
	}

	private long insertNegotiate() {
		long volunteerPortfolioId = insertVolunteerPortfolio();
		long conversationId = jdbc.sql("insert into conversations (type) values ('NEGOTIATE') returning id")
				.query(Long.class).single();
		return jdbc.sql("""
				insert into negotiates (conversation_id, proposal_id, sponsor_portfolio_id, volunteer_portfolio_id)
				values (?, ?, ?, ?) returning id
				""").params(conversationId, insertProposal(volunteerPortfolioId), insertSponsorPortfolio(),
				volunteerPortfolioId).query(Long.class).single();
	}

	private void insertPaymentOrder(long negotiateId, long checklistItemId, String status) {
		jdbc.sql("""
				insert into payment_orders (negotiate_id, checklist_item_id, amount, status, app_trans_id,
				    recipient_snapshot, expires_at)
				values (?, ?, 1000000, cast(? as payment_order_status), gen_random_uuid()::text, '{}', now())
				""").params(negotiateId, checklistItemId, status).update();
	}

}

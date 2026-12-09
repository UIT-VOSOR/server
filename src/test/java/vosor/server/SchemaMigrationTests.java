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
 * Kiểm tra schema do migration Flyway dựng ra khớp với ERD: đủ bảng, enum và các ràng buộc CHECK.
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
				// portfolio
				"admins", "accounts", "sponsors", "organizers", "fields", "account_fields",
				"verification_requests", "organization_warnings",
				// marketplace
				"programs", "program_fields", "proposals", "sponsorship_packages", "package_fields",
				"contract_templates", "applications", "interests", "interest_packages",
				// messaging
				"conversations", "messages",
				// bidding
				"bidding_sessions", "bidding_invitations", "bids",
				// deal, wallet
				"deals", "contracts", "receipt_confirmations",
				// postreport
				"benefit_evidences", "benefit_completions", "surveys", "reviews",
				// moderation, notification
				"violation_reports", "account_sanctions", "notifications",
				// hạ tầng
				"event_publication", "shedlock", "flyway_schema_history");
	}

	@Test
	void createsAllEnumTypesFromErd() {
		List<String> enums = jdbc.sql("select typname from pg_type where typtype = 'e'")
				.query(String.class).list();

		assertThat(enums).containsExactlyInAnyOrder(
				"account_type", "account_status", "verification_status", "sanction_type", "org_warning_type",
				"program_scale_level", "package_type", "proposal_source", "file_format", "request_status",
				"bidding_subject_type", "participation_mode", "bidding_status", "deal_source", "deal_status",
				"deal_completion_method", "completion_response", "report_target_type", "report_status",
				"report_action", "notification_type");
	}

	@Test
	void rejectsProgramEndingBeforeItStarts() {
		long organizerId = insertOrganizer();

		assertThatThrownBy(() -> jdbc.sql("""
				insert into programs (organizer_id, name, start_date, end_date)
				values (?, 'Chương trình', date '2027-03-10', date '2027-03-09')
				""").param(organizerId).update())
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("programs_date_range_chk");
	}

	@Test
	void rejectsBiddingSessionLongerThan24Hours() {
		long accountId = insertAccount("ORGANIZER");
		long programId = insertProgram(insertOrganizer());

		assertThatThrownBy(() -> jdbc.sql("""
				insert into bidding_sessions (owner_account_id, subject_type, program_id, title, start_at, end_at)
				values (?, 'PROGRAM', ?, 'Phiên', timestamptz '2027-03-10 08:00Z', timestamptz '2027-03-11 08:01Z')
				""").params(accountId, programId).update())
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("bidding_sessions_duration_chk");
	}

	@Test
	void rejectsDealWhoseReferenceDoesNotMatchSource() {
		long sponsorId = insertSponsor();
		long organizerId = insertOrganizer();
		long programId = insertProgram(organizerId);
		long packageId = jdbc.sql("""
				insert into sponsorship_packages (sponsor_id, name, type, value)
				values (?, 'Gói', 'CASH', 10000000) returning id
				""").param(sponsorId).query(Long.class).single();

		assertThatThrownBy(() -> jdbc.sql("""
				insert into deals (sponsor_id, organizer_id, program_id, package_id, source)
				values (?, ?, ?, ?, 'APPLICATION')
				""").params(sponsorId, organizerId, programId, packageId).update())
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("deals_source_ref_chk");
	}

	@Test
	void rejectsViolationReportWithMismatchedTarget() {
		long reporterId = insertAccount("SPONSOR");
		long targetAccountId = insertAccount("ORGANIZER");

		assertThatThrownBy(() -> jdbc.sql("""
				insert into violation_reports (reporter_account_id, target_type, target_account_id, reason)
				values (?, 'PROGRAM', ?, 'Lý do')
				""").params(reporterId, targetAccountId).update())
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("violation_reports_target_chk");
	}

	private long insertAccount(String accountType) {
		return jdbc.sql("""
				insert into accounts (email, password_hash, account_type)
				values (gen_random_uuid() || '@vosor.test', 'hash', cast(? as account_type)) returning id
				""").param(accountType).query(Long.class).single();
	}

	private long insertOrganizer() {
		return jdbc.sql("insert into organizers (account_id, org_name) values (?, 'CLB') returning id")
				.param(insertAccount("ORGANIZER")).query(Long.class).single();
	}

	private long insertSponsor() {
		return jdbc.sql("insert into sponsors (account_id, company_name) values (?, 'Công ty') returning id")
				.param(insertAccount("SPONSOR")).query(Long.class).single();
	}

	private long insertProgram(long organizerId) {
		return jdbc.sql("""
				insert into programs (organizer_id, name, start_date) values (?, 'Chương trình', date '2027-03-10')
				returning id
				""").param(organizerId).query(Long.class).single();
	}

}

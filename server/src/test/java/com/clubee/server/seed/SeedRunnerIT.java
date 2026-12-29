package com.clubee.server.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.entity.AccountType;
import com.clubee.server.modules.account.service.AccountService;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "clubee.seed.password=matkhau123")
@ActiveProfiles("dev")
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class SeedRunnerIT {

	private static final List<String> SEEDED_TABLES = List.of(
		"account",
		"club",
		"term",
		"org_department",
		"membership",
		"membership_status_change",
		"membership_department_stint",
		"leave_request",
		"org_club_role",
		"org_permission_group",
		"position_assignment",
		"club_news",
		"club_event",
		"event_subcommittee",
		"event_staff",
		"event_staff_signup_request",
		"event_registration",
		"event_cohost",
		"club_session",
		"session_registration",
		"absence_request",
		"session_attendance_record",
		"session_attendance_change",
		"event_attendance_day",
		"event_attendance_record",
		"event_guest_checkin",
		"club_task",
		"task_collaborator",
		"task_prerequisite",
		"task_history",
		"task_comment",
		"task_overdue_record",
		"asset",
		"asset_history",
		"asset_loan",
		"asset_incident",
		"fund",
		"fin_transaction",
		"dues_campaign",
		"dues_item",
		"dues_payment",
		"advance",
		"advance_line",
		"contribution_rule_set",
		"contribution_record",
		"club_document",
		"club_document_tag",
		"club_document_version",
		"recruitment",
		"recruitment_judge",
		"recruitment_application",
		"recruitment_round_result",
		"recruitment_interview_slot",
		"recruitment_interview_booking",
		"recruitment_scorecard",
		"notification",
		"notification_recipient",
		"notification_preference",
		"audit_log",
		"stored_file");

	@Autowired
	private SeedRunner seedRunner;

	@Autowired
	private AccountService accountService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void seedsFullDemoDataOnStartupWithoutDuplicates() {
		Map<String, Integer> before = snapshotCounts();

		assertThat(before.get("account")).isEqualTo(25);
		assertThat(before.get("club")).isEqualTo(3);
		assertThat(before.get("term")).isEqualTo(4);
		assertThat(before.get("org_department")).isEqualTo(8);
		assertThat(before.get("membership")).isEqualTo(29);
		assertThat(before.get("membership_status_change")).isEqualTo(56);
		assertThat(before.get("membership_department_stint")).isEqualTo(27);
		assertThat(before.get("leave_request")).isEqualTo(1);
		assertThat(before.get("club_news")).isEqualTo(6);
		assertThat(before.get("club_event")).isEqualTo(12);
		assertThat(before.get("event_subcommittee")).isEqualTo(3);
		assertThat(before.get("event_cohost")).isEqualTo(2);
		assertThat(before.get("club_session")).isEqualTo(7);
		assertThat(before.get("club_task")).isEqualTo(12);
		assertThat(before.get("asset")).isEqualTo(8);
		assertThat(before.get("asset_loan")).isEqualTo(6);
		assertThat(before.get("asset_incident")).isEqualTo(2);
		assertThat(before.get("fund")).isEqualTo(6);
		assertThat(before.get("dues_campaign")).isEqualTo(2);
		assertThat(before.get("advance")).isEqualTo(6);
		assertThat(before.get("contribution_rule_set")).isEqualTo(3);
		assertThat(before.get("contribution_record")).isGreaterThanOrEqualTo(25);
		assertThat(before.get("club_document")).isEqualTo(5);
		assertThat(before.get("club_document_version")).isEqualTo(6);
		assertThat(before.get("recruitment")).isEqualTo(4);
		assertThat(before.get("recruitment_judge")).isEqualTo(3);
		assertThat(before.get("recruitment_application")).isEqualTo(12);
		assertThat(before.get("recruitment_round_result")).isEqualTo(15);
		assertThat(before.get("recruitment_interview_slot")).isEqualTo(4);
		assertThat(before.get("recruitment_interview_booking")).isEqualTo(4);
		assertThat(before.get("recruitment_scorecard")).isEqualTo(5);
		assertThat(before.get("notification")).isEqualTo(7);
		assertThat(before.get("audit_log")).isGreaterThanOrEqualTo(9);
		assertThat(before.get("stored_file")).isGreaterThanOrEqualTo(20);

		// Chạy lại lần 2 phải idempotent 100%, không tăng thêm bất kỳ bản ghi nào
		seedRunner.run(new DefaultApplicationArguments());

		Map<String, Integer> after = snapshotCounts();
		assertThat(after).containsExactlyEntriesOf(before);

		assertThat(foundersByClub()).containsExactlyInAnyOrder(
			"CLB Guitar Sinh viên: anh.nguyen@demo.test",
			"CLB Tiếng Anh Giao tiếp: tu.chau@demo.test",
			"Đội Tình nguyện Xanh: tam.duong@demo.test");
		assertThat(runningTermsPerClub()).containsExactly(1, 1, 1);
		assertThat(activeDepartmentsOutsideRunningTerm()).isZero();
		assertThat(clubsWithBothImages()).isEqualTo(3);
		assertThat(eventsWithCover()).isEqualTo(12);
		assertThat(recruitmentsByPhase()).containsExactlyInAnyOrder("CLB Guitar Sinh viên: CLOSED", "CLB Guitar Sinh viên: OPEN",
			"CLB Tiếng Anh Giao tiếp: REVIEWING", "Đội Tình nguyện Xanh: RESULTS");
		assertThat(jdbcTemplate.queryForObject("""
			SELECT COUNT(*) FROM position_assignment p JOIN recruitment r ON r.id = p.scope_id
			WHERE p.role = 'JUDGE' AND p.revoked_at IS NULL AND p.start_on < r.opens_at::date
			""", Integer.class)).isEqualTo(3);
		assertThat(applicationsByStatus()).containsExactlyInAnyOrder("ADMITTED 1", "DECLINED 1", "ELIMINATED 1", "NOT_ADMITTED 2",
			"RESERVE 2", "SUBMITTED 5");

		assertThat(accountService.authenticate("anh.nguyen@demo.test", "matkhau123").getAccountType())
			.isEqualTo(AccountType.USER);
		assertThat(accountService.authenticate("admin@demo.test", "matkhau123").getAccountType())
			.isEqualTo(AccountType.ADMIN);
		assertLoginError("khanh.vuong@demo.test", ErrorCode.ACCOUNT_LOCKED);
		assertLoginError("lan.to@demo.test", ErrorCode.EMAIL_NOT_VERIFIED);
	}

	private Map<String, Integer> snapshotCounts() {
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (String table : SEEDED_TABLES) {
			Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
			counts.put(table, count == null ? 0 : count);
		}
		return counts;
	}

	private List<String> foundersByClub() {
		return jdbcTemplate.queryForList("""
			SELECT DISTINCT c.name || ': ' || a.email
			FROM club c
			JOIN term t ON t.club_id = c.id AND t.status = 'RUNNING'
			JOIN membership m ON m.club_id = c.id AND m.status = 'ACTIVE'
			JOIN position_assignment p ON p.club_id = c.id AND p.account_id = m.account_id
				AND p.role = 'PRESIDENT' AND p.term_id = t.id AND p.revoked_at IS NULL
			JOIN account a ON a.id = m.account_id
			""", String.class);
	}

	private List<Integer> runningTermsPerClub() {
		return jdbcTemplate.queryForList("""
			SELECT COUNT(t.id)
			FROM club c
			LEFT JOIN term t ON t.club_id = c.id AND t.status = 'RUNNING'
			GROUP BY c.id
			""", Integer.class);
	}

	private Integer activeDepartmentsOutsideRunningTerm() {
		return jdbcTemplate.queryForObject("""
			SELECT COUNT(*) FROM org_department d JOIN term t ON t.id = d.term_id
			WHERE d.status = 'ACTIVE' AND t.status <> 'RUNNING'
			""", Integer.class);
	}

	private Integer clubsWithBothImages() {
		return jdbcTemplate.queryForObject(
			"SELECT COUNT(*) FROM club WHERE logo_file_id IS NOT NULL AND cover_file_id IS NOT NULL",
			Integer.class);
	}

	private Integer eventsWithCover() {
		return jdbcTemplate.queryForObject(
			"SELECT COUNT(*) FROM club_event WHERE cover_file_id IS NOT NULL",
			Integer.class);
	}

	private List<String> recruitmentsByPhase() {
		return jdbcTemplate.queryForList("""
			SELECT c.name || ': ' || CASE WHEN r.closed_at IS NOT NULL THEN 'CLOSED' WHEN r.finalized_at IS NOT NULL THEN 'RESULTS'
				WHEN r.closes_at <= now() THEN 'REVIEWING' WHEN r.opens_at <= now() THEN 'OPEN' ELSE 'UPCOMING' END
			FROM recruitment r JOIN club c ON c.id = r.club_id WHERE r.created_at < r.opens_at
			""", String.class);
	}

	private List<String> applicationsByStatus() {
		return jdbcTemplate.queryForList(
			"SELECT status || ' ' || COUNT(*) FROM recruitment_application GROUP BY status", String.class);
	}

	private void assertLoginError(String email, ErrorCode expected) {
		assertThatThrownBy(() -> accountService.authenticate(email, "matkhau123"))
			.isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.getErrorCode()).isEqualTo(expected));
	}

}

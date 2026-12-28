package com.clubee.server.modules.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.contribution.api.ActivityRef;
import com.clubee.server.modules.contribution.api.AttendanceMark;
import com.clubee.server.modules.contribution.api.ContributionLedger;
import com.clubee.server.modules.contribution.api.ContributionRefType;
import com.clubee.server.modules.contribution.api.EventRole;
import com.clubee.server.modules.contribution.api.EventStaffRole;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.TestPositionFixtures;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class StatisticsFlowIT {
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

	private static final String RULES = """
		{"rules": {"attendance": {"PRESENT": 10, "LATE": 5, "EXCUSED": 0, "ABSENT": -5}, "taskDone": 8,
		 "taskLatePenalty": 3, "eventRoles": {"EVENT_LEAD": 20, "SUBCOMMITTEE_LEAD": 15, "MEMBER": 10,
		 "COLLABORATOR": 5}}, "version": 0}
		""";

	private static final String COPY_RECORD = """
		INSERT INTO contribution_record (id, club_id, account_id, source, ref_type, ref_id, ref_day, ref_label,
			detail, points, recorded_at, rule_set_id, created_at, updated_at, version)
		SELECT gen_random_uuid(), club_id, account_id, source, ref_type, ref_id, ref_day, ref_label, detail, points,
			recorded_at, rule_set_id, created_at, updated_at, version
		FROM contribution_record WHERE club_id = ? AND %s LIMIT 1
		""";

	private static final String INSERT_TRANSACTION = """
		INSERT INTO fin_transaction (id, club_id, fund_id, target_fund_id, type, direction, amount, category,
			description, search_text, occurred_on, status, proposer_id, posted_at, sort_date, sort_at, created_at,
			updated_at, version)
		VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, ?, ?, 'Giao dịch thử', 'giao dich thu', ?, ?, ?, now(), ?, now(),
			now(), now(), 0)
		""";

	private static final String INSERT_ADVANCE = """
		INSERT INTO advance (id, club_id, fund_id, requester_id, amount, purpose, category, settle_by, status,
			pending_lines, confirmed_amount, created_at, updated_at, version)
		VALUES (gen_random_uuid(), ?, ?, ?, 90000, 'Mua nước uống', 'FOOD', ?, 'PROPOSED', 0, 0, now(), now(), 0)
		""";

	private static final String INSERT_GUEST = """
		INSERT INTO event_registration (id, event_id, club_id, guest_full_name, guest_email, guest_code, status,
			registered_at, created_at, updated_at, version)
		VALUES (?, ?, ?, 'Khách Mời', ?, ?, ?, now(), now(), now(), 0)
		""";

	private static final String INSERT_CHECK_IN = """
		INSERT INTO event_guest_checkin (id, event_id, club_id, day_date, registration_id, checked_in_by, checked_in_at,
			created_at, updated_at, version)
		VALUES (gen_random_uuid(), ?, ?, ?, ?, ?, now(), now(), now(), 0)
		""";

	private static final String INSERT_COHOST = """
		INSERT INTO event_cohost (id, event_id, host_club_id, cohost_club_id, cohost_club_name, status, invited_by,
			invited_at, created_at, updated_at, version)
		VALUES (gen_random_uuid(), ?, ?, ?, 'CLB Kịch', 'ACCEPTED', ?, now(), now(), now(), 0)
		""";

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private PositionAssignmentRepository positionRepository;

	@Autowired
	private ContributionLedger ledger;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void attendanceTasksAndEventRolesAwardPointsOnce() throws Exception {
		Activities activities = runActivities();
		String clubId = activities.clubId;

		JsonNode an = contributions(activities.an, clubId);
		assertThat(an.path("total").asLong()).isEqualTo(38);
		assertThat(totals(an)).containsExactlyInAnyOrder("ATTENDANCE 15/3", "TASK 13/2", "EVENT_ROLE 10/1");
		LocalDate firstDay = activities.eventDays.getFirst();
		assertThat(an.path("records").toString())
			.contains("(" + firstDay.format(DAY) + ")", "(" + firstDay.plusDays(1).format(DAY) + ")",
				"Hoàn thành đúng hạn", "Hoàn thành trễ hạn", "Nhân sự BTC");
		JsonNode binh = contributions(activities.binh, clubId);
		assertThat(totals(binh)).containsExactlyInAnyOrder("ATTENDANCE -5/1", "ATTENDANCE_EDIT 10/1");
		assertThat(binh.path("records").toString()).contains("Sửa điểm danh: Vắng không phép → Đi muộn");
		assertThat(totals(contributions(activities.president, clubId)))
			.containsExactlyInAnyOrder("ATTENDANCE -5/1", "EVENT_ROLE 20/1");

		UUID club = UUID.fromString(clubId);
		UUID anId = accountId(activities.an);
		Instant now = Instant.now();
		ledger.recordAttendance(
			new ActivityRef(club, ContributionRefType.SESSION, UUID.fromString(activities.sessionId), "Sinh hoạt"), null,
			Map.of(anId, AttendanceMark.PRESENT), now);
		ledger.recordAttendance(
			new ActivityRef(club, ContributionRefType.EVENT, UUID.fromString(activities.eventId), "Hội trại"), firstDay,
			Map.of(anId, AttendanceMark.PRESENT), now);
		ledger.recordTaskDone(
			new ActivityRef(club, ContributionRefType.TASK, UUID.fromString(activities.taskId), "Viết kế hoạch"), anId,
			now, now);
		ledger.recordEventRoles(
			new ActivityRef(club, ContributionRefType.EVENT, UUID.fromString(activities.eventId), "Hội trại"),
			List.of(new EventStaffRole(anId, EventRole.EVENT_LEAD)), now);
		assertThat(contributions(activities.an, clubId).path("total").asLong()).isEqualTo(38);

		for (String kept : List.of("source = 'ATTENDANCE' AND ref_day IS NULL",
			"source = 'ATTENDANCE' AND ref_day IS NOT NULL", "source = 'TASK'", "source = 'EVENT_ROLE'")) {
			assertThatThrownBy(() -> jdbcTemplate.update(COPY_RECORD.formatted(kept), club))
				.as(kept)
				.isInstanceOf(DuplicateKeyException.class);
		}
		assertThat(jdbcTemplate.update(COPY_RECORD.formatted("source = 'ATTENDANCE_EDIT'"), club)).isEqualTo(1);
	}

	@Test
	void clubReportMatchesActivities() throws Exception {
		Activities activities = runActivities();
		UUID club = UUID.fromString(activities.clubId);
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		runFinance(activities);
		runAssets(activities);
		addSessionsOutsideTheReport(activities);
		Session former = signUp("stat-former-" + UUID.randomUUID() + "@example.com", "Phạm Đã Rời");
		join(club, former);
		Session refused = signUp("stat-refused-" + UUID.randomUUID() + "@example.com", "Trần Chưa Vào");
		join(club, refused);
		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE club_id = ? AND account_id IN (?, ?)",
			today, club, accountId(former), accountId(refused));
		jdbcTemplate.update("UPDATE membership SET joined_on = NULL WHERE club_id = ? AND account_id = ?", club,
			accountId(refused));
		String report = "/clubs/" + activities.clubId + "/club-report";
		String range = "period=CUSTOM&from=" + today.minusDays(3) + "&to=" + today.plusDays(1);

		JsonNode body = ok(activities.president, "GET", report + "?" + range, null);
		assertThat(body.path("club").path("id").asString()).isEqualTo(activities.clubId);
		assertThat(body.path("range").path("from").asString()).isEqualTo(today.minusDays(3).toString());
		assertThat(numbers(body.path("members"), "probation", "active", "onLeave", "joined", "left"))
			.containsExactly(0L, 3L, 0L, 1L, 1L);
		JsonNode sessions = body.path("attendance").path("sessions");
		assertThat(sessions.size()).isEqualTo(1);
		assertThat(sessions.get(0).path("sessionId").asString()).isEqualTo(activities.sessionId);
		assertThat(sessions.get(0).path("departmentName").isNull()).isTrue();
		assertThat(sessions.get(0).path("closed").asBoolean()).isTrue();
		assertThat(numbers(body.path("attendance").path("overall"), "present", "late", "excused", "absent", "total"))
			.containsExactly(1L, 1L, 0L, 1L, 3L);
		assertThat(body.path("attendance").path("overall").path("rate").asDouble()).isEqualTo(2.0 / 3);
		assertThat(body.path("events").path("total").asLong()).isEqualTo(1);
		assertThat(body.path("events").path("byStatus").get(0).path("status").asString()).isEqualTo("CLOSED");
		assertThat(numbers(body.path("finance"), "income", "expense", "net", "generalBalance", "eventFundsBalance"))
			.containsExactly(800_000L, 200_000L, 600_000L, 450_000L, 200_000L);
		JsonNode finance = ok(activities.president, "GET", "/clubs/" + activities.clubId + "/finance-report?" + range,
			null);
		assertThat(numbers(finance, "totalIncome", "totalExpense", "net"))
			.isEqualTo(numbers(body.path("finance"), "income", "expense", "net"));
		JsonNode funds = ok(activities.president, "GET", "/clubs/" + activities.clubId + "/funds", null);
		assertThat(funds.path("content").toString()).contains("\"balance\":450000", "\"balance\":200000");
		assertThat(numbers(body.path("assets"), "assetCount", "good", "damaged", "lost", "disposed", "heldValue",
			"onLoan", "overdueLoans", "loansInRange", "incidentsInRange"))
			.containsExactly(2L, 6L, 1L, 0L, 0L, 3_600_000L, 2L, 1L, 2L, 1L);

		HttpResponse<byte[]> file = activities.president.download(report + "/export?format=xlsx&" + range);
		assertThat(file.statusCode()).isEqualTo(200);
		assertThat(file.headers().firstValue("Content-Disposition").orElseThrow()).contains("bao-cao-clb-");
		assertThat(ExportReader.table(file.body(), "Tổng quan")).contains(List.of("Chuyên cần chung", "67%"),
			List.of("Tổng thu", "800000"), List.of("Số dư quỹ sự kiện", "200000"), List.of("Sự cố trong kỳ", "1"));
		assertThat(ExportReader.table(file.body(), "Chuyên cần theo buổi").get(1))
			.startsWith("Sinh hoạt định kỳ").endsWith("Toàn CLB", "Có", "1", "1", "0", "1", "67%");
		assertThat(ExportReader.table(file.body(), "Sự kiện")).contains(List.of("Đã đóng", "1"));
		assertThat(exportAudits(club)).isZero();

		assertThat(error(activities.an, report + "?" + range)).isEqualTo("403 FORBIDDEN");
		assertThat(error(former, report + "?" + range)).isEqualTo("403 NOT_A_MEMBER");
		assertThat(error(activities.an, "/clubs/" + UUID.randomUUID() + "/club-report?" + range))
			.isEqualTo("404 CLUB_NOT_FOUND");
		assertThat(error(activities.president, report + "/export?format=docx&period=YEAR"))
			.isEqualTo("400 VALIDATION");
	}

	@Test
	void personalReportFollowsThePersonEvenAfterLeaving() throws Exception {
		Activities activities = runActivities();
		UUID club = UUID.fromString(activities.clubId);
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		openDues(activities, today.plusDays(5));
		String oldTask = runTask(activities, "Việc tháng trước", false);
		jdbcTemplate.update("UPDATE task_history SET at = ? WHERE task_id = ?",
			Timestamp.from(Instant.now().minus(Duration.ofDays(20))), UUID.fromString(oldTask));
		planTask(activities, "Việc còn hạn");
		makeOverdue(planTask(activities, "Việc quá hạn"));
		String query = "?clubId=" + activities.clubId + "&period=CUSTOM&from=" + today.minusDays(3) + "&to="
			+ today.plusDays(5);

		JsonNode history = ok(activities.an, "GET", "/me/attendance" + query, null);
		List<String> rows = new ArrayList<>();
		history.path("content").forEach(row -> rows.add(String.join(" ", row.path("date").asString(),
			row.path("activity").path("type").asString(), row.path("activity").path("title").asString(),
			row.path("status").asString(), row.path("method").asString(), row.path("edited").asString())));
		assertThat(rows).containsExactly(today + " SESSION Sinh hoạt định kỳ PRESENT MANUAL false",
			today.minusDays(1) + " EVENT Hội trại ABSENT MANUAL false",
			today.minusDays(2) + " EVENT Hội trại PRESENT MANUAL false");
		assertThat(numbers(history.path("tally"), "present", "late", "excused", "absent", "total"))
			.containsExactly(2L, 0L, 0L, 1L, 3L);
		JsonNode secondPage = ok(activities.an, "GET", "/me/attendance" + query + "&page=1&size=2", null);
		assertThat(numbers(secondPage, "page", "size", "totalElements", "totalPages"))
			.containsExactly(1L, 2L, 3L, 2L);
		assertThat(secondPage.path("content").size()).isEqualTo(1);
		assertThat(secondPage.path("tally").path("total").asLong()).isEqualTo(3);
		JsonNode edited = ok(activities.binh, "GET", "/me/attendance" + query, null).path("content").get(0);
		assertThat(edited.path("status").asString()).isEqualTo("LATE");
		assertThat(edited.path("edited").asBoolean()).isTrue();

		JsonNode report = ok(activities.an, "GET", "/me/report" + query, null);
		assertThat(report.path("club").path("id").asString()).isEqualTo(activities.clubId);
		assertThat(report.path("attendance")).isEqualTo(history.path("tally"));
		assertThat(numbers(report.path("tasks"), "doneOnTime", "doneLate", "open", "overdue"))
			.containsExactly(1L, 1L, 2L, 1L);
		assertThat(report.path("dues").size()).isEqualTo(1);
		assertThat(report.path("dues").get(0).path("status").asString()).isEqualTo("PARTIAL");
		assertThat(numbers(report.path("dues").get(0), "amountDue", "paid")).containsExactly(50_000L, 20_000L);
		assertThat(report.path("contribution").path("total").asLong()).isEqualTo(46);
		assertThat(totals(report.path("contribution"))).containsExactly("ATTENDANCE 15/3", "TASK 21/3",
			"EVENT_ROLE 10/1");
		assertThat(numbers(ok(activities.binh, "GET", "/me/report" + query, null).path("tasks"), "doneOnTime",
			"doneLate", "open", "overdue")).containsExactly(0L, 0L, 0L, 0L);

		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE club_id = ? AND account_id = ?",
			today, club, accountId(activities.an));
		assertThat(ok(activities.an, "GET", "/me/attendance" + query, null)).isEqualTo(history);
		assertThat(ok(activities.an, "GET", "/me/report" + query, null)).isEqualTo(report);
		HttpResponse<byte[]> file = activities.an.download("/me/report/export" + query + "&format=xlsx");
		assertThat(file.statusCode()).isEqualTo(200);
		assertThat(file.headers().firstValue("Content-Disposition").orElseThrow()).contains("bao-cao-ca-nhan-");
		assertThat(ExportReader.heading(file.body(), "Tổng quan").getFirst())
			.isEqualTo("Báo cáo cá nhân - Nguyễn Văn An");
		assertThat(ExportReader.table(file.body(), "Tổng quan")).contains(List.of("Tỉ lệ chuyên cần", "67%"),
			List.of("Việc xong trễ", "1"), List.of("Điểm đóng góp trong kỳ", "46"), List.of("Điểm từ công việc", "21"));
		assertThat(ExportReader.table(file.body(), "Đóng quỹ")).contains(
			List.of("Học kỳ 1", today.plusDays(5).format(DAY), "50000", "20000"));
		assertThat(exportAudits(club)).isZero();

		Session outsider = signUp("stat-outsider-" + UUID.randomUUID() + "@example.com", "Hoàng Người Ngoài");
		for (String path : List.of("/me/attendance", "/me/report", "/me/report/export")) {
			assertThat(error(outsider, path + query)).isEqualTo("403 NOT_A_MEMBER");
			assertThat(error(activities.an, path)).isEqualTo("403 NOT_A_MEMBER");
			assertThat(error(activities.an, path + "?format=xlsx&period=YEAR&clubId=" + activities.clubId))
				.isEqualTo("400 VALIDATION");
		}
	}

	@Test
	void eventReportFollowsRoleAndStatus() throws Exception {
		Activities activities = runActivities();
		UUID club = UUID.fromString(activities.clubId);
		UUID eventId = UUID.fromString(activities.eventId);
		runFinance(activities);
		addPendingEventMoney(activities);
		addGuests(activities);
		addSubcommitteeTasks(activities);
		Session partner = signUp("stat-partner-" + UUID.randomUUID() + "@example.com", "Vũ Đồng Tổ Chức");
		UUID partnerClub = UUID.fromString(created(partner, "/clubs", """
			{"name": "CLB Kịch %s", "shortName": "KI", "field": "Văn nghệ", "description": "Câu lạc bộ đồng tổ chức."}
			""".formatted(UUID.randomUUID().toString().substring(0, 8))));
		jdbcTemplate.update(INSERT_COHOST, eventId, club, partnerClub, accountId(activities.president));
		Session outsider = signUp("stat-stranger-" + UUID.randomUUID() + "@example.com", "Hoàng Người Lạ");
		Session member = signUp("stat-member-" + UUID.randomUUID() + "@example.com", "Bùi Thành Viên");
		join(club, member);
		String event = "/clubs/" + activities.clubId + "/events/" + activities.eventId;
		String report = event + "/report";
		jdbcTemplate.update("UPDATE club_event SET status = 'APPROVED', lead_account_id = ? WHERE id = ?",
			accountId(activities.binh), eventId);

		JsonNode body = ok(activities.binh, "GET", report, null);
		assertThat(numbers(body.path("registrations"), "capacity", "confirmed", "waitlisted", "reconfirmPending",
			"cancelled", "guests", "guestsCheckedIn")).containsExactly(50L, 2L, 1L, 0L, 1L, 2L, 1L);
		List<String> days = new ArrayList<>();
		body.path("attendance").forEach(day -> days.add(day.path("day").asString() + " " + day.path("closed").asString()
			+ " " + day.path("expected").asLong() + " "
			+ numbers(day.path("tally"), "present", "late", "excused", "absent", "total")));
		assertThat(days).containsExactly(activities.eventDays.getFirst() + " true 1 [1, 0, 0, 0, 1]",
			activities.eventDays.getLast() + " true 1 [0, 0, 0, 1, 1]");
		JsonNode logistics = body.path("tasks").path("subcommittees").get(0);
		assertThat(body.path("tasks").path("subcommittees").size()).isEqualTo(1);
		assertThat(logistics.path("name").asString()).isEqualTo("Hậu cần");
		assertThat(numbers(logistics.path("counts"), "total", "assigned", "inProgress", "pendingReview", "done",
			"overdue")).containsExactly(3L, 2L, 0L, 0L, 1L, 1L);
		assertThat(body.path("tasks").path("total")).isEqualTo(logistics.path("counts"));
		List<String> staff = new ArrayList<>();
		body.path("staff").forEach(row -> staff.add(row.path("person").path("fullName").asString() + " "
			+ row.path("role").asString() + " " + row.path("subcommitteeName").asString("-") + " "
			+ numbers(row, "open", "done", "overdue", "presentDays", "days")));
		assertThat(staff).containsExactly("Đỗ Thị Bình LEAD - [0, 0, 0, 0, 2]",
			"Nguyễn Văn An MEMBER Hậu cần [2, 1, 1, 1, 2]");
		assertThat(numbers(body.path("fund"), "balance", "income", "expense", "pendingCount", "pendingAmount",
			"openAdvanceCount")).containsExactly(200_000L, 300_000L, 100_000L, 2L, 50_000L, 1L);
		assertThat(ok(activities.president, "GET", report, null)).isEqualTo(body);

		for (Session organizer : List.of(activities.an, partner)) {
			JsonNode limited = ok(organizer, "GET", report, null);
			assertThat(limited.path("staff").isNull()).isTrue();
			assertThat(limited.path("fund").path("pendingCount").isNull()).isTrue();
			assertThat(limited.path("fund").path("pendingAmount").isNull()).isTrue();
			assertThat(limited.path("fund").path("balance").asLong()).isEqualTo(200_000);
			assertThat(limited.path("tasks")).isEqualTo(body.path("tasks"));
			assertThat(ok(organizer, "GET", event, null).path("allowedActions").toString()).contains("VIEW_REPORT");
			HttpResponse<byte[]> file = organizer.download(report + "/export?format=xlsx");
			assertThat(file.statusCode()).isEqualTo(200);
			assertThat(ExportReader.sheets(file.body()))
				.containsExactly("Tổng quan", "Điểm danh", "Việc theo tiểu ban");
		}
		assertThat(exportAudits(club)).isZero();
		assertThat(error(member, report)).isEqualTo("403 FORBIDDEN");
		assertThat(error(member, report + "/export?format=docx")).isEqualTo("403 FORBIDDEN");
		assertThat(error(outsider, report)).isEqualTo("404 EVENT_NOT_FOUND");
		assertThat(error(outsider, report + "/export?format=docx")).isEqualTo("404 EVENT_NOT_FOUND");
		assertThat(error(activities.president, report + "/export?format=docx")).isEqualTo("400 VALIDATION");

		jdbcTemplate.update("UPDATE club_event SET status = 'CLOSED' WHERE id = ?", eventId);
		assertThat(ok(activities.president, "GET", report, null)).isEqualTo(body);
		HttpResponse<byte[]> file = activities.president.download(report + "/export?format=xlsx");
		assertThat(file.statusCode()).isEqualTo(200);
		assertThat(file.headers().firstValue("Content-Disposition").orElseThrow())
			.contains("bao-cao-su-kien-hoi-trai-");
		assertThat(ExportReader.table(file.body(), "Tổng quan")).contains(List.of("Khách mời đã có mặt", "1"),
			List.of("Việc quá hạn", "1"), List.of("Số dư quỹ", "200000"));
		assertThat(ExportReader.table(file.body(), "Điểm danh")).contains(
			List.of(activities.eventDays.getFirst().format(DAY), "Có", "1", "1", "0", "0", "0", "100%"));
		assertThat(ExportReader.table(file.body(), "Nhân sự BTC")).contains(
			List.of("Nguyễn Văn An", "Hậu cần", "2", "1", "1", "1/2"));
		assertThat(exportAudits(club)).isEqualTo(1);
		assertThat(error(activities.binh, report)).isEqualTo("403 FORBIDDEN");
		assertThat(error(activities.an, report)).isEqualTo("403 FORBIDDEN");
		assertThat(error(partner, report)).isEqualTo("404 EVENT_NOT_FOUND");
	}

	@Test
	void departmentReportRepeatsEachMembersOwnNumbers() throws Exception {
		Activities activities = runActivities();
		planTask(activities, "Việc còn hạn");
		makeOverdue(planTask(activities, "Việc quá hạn"));
		UUID club = UUID.fromString(activities.clubId);
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		String base = "/clubs/" + activities.clubId;
		String content = created(activities.president, base + "/departments", """
			{"name": "Nội dung", "description": ""}
			""");
		String support = created(activities.president, base + "/departments", """
			{"name": "Hậu cần", "description": ""}
			""");
		assertThat(jdbcTemplate.update(
			"UPDATE membership SET main_department_id = ? WHERE club_id = ? AND account_id IN (?, ?)",
			UUID.fromString(content), club, accountId(activities.an), accountId(activities.binh))).isEqualTo(2);
		created(activities.president, base + "/positions", """
			{"userId": "%s", "role": "DEPARTMENT_HEAD", "scopeId": "%s", "startOn": "%s", "endOn": "%s"}
			""".formatted(accountId(activities.an), content, today, fixtureTerms.findCurrent(club).orElseThrow().endOn()));
		String range = "period=CUSTOM&from=" + today.minusDays(3) + "&to=" + today.plusDays(1);
		String report = base + "/departments/" + content + "/report";

		JsonNode body = ok(activities.an, "GET", report + "?" + range, null);
		assertThat(body.path("department").path("name").asString()).isEqualTo("Nội dung");
		List<String> rows = new ArrayList<>();
		body.path("rows").forEach(row -> rows.add(row.path("person").path("fullName").asString() + " "
			+ row.path("status").asString() + " " + row.path("positionTitle").asString("-")));
		assertThat(rows).containsExactly("Nguyễn Văn An ACTIVE Trưởng ban", "Đỗ Thị Bình ACTIVE -");
		String own = "/me/report?clubId=" + activities.clubId + "&" + range;
		List<Session> members = List.of(activities.an, activities.binh);
		for (int index = 0; index < members.size(); index++) {
			JsonNode personal = ok(members.get(index), "GET", own, null);
			assertThat(body.path("rows").get(index).path("tasks")).isEqualTo(personal.path("tasks"));
			assertThat(body.path("rows").get(index).path("attendance")).isEqualTo(personal.path("attendance"));
		}
		assertThat(numbers(body.path("rows").get(0).path("tasks"), "doneOnTime", "doneLate", "open", "overdue"))
			.containsExactly(1L, 1L, 2L, 1L);
		assertThat(ok(activities.president, "GET", report + "?" + range, null)).isEqualTo(body);

		assertThat(departmentNames(activities.president, base)).containsExactly("Hậu cần", "Nội dung");
		assertThat(departmentNames(activities.an, base)).containsExactly("Nội dung");
		assertThat(departmentNames(activities.binh, base)).isEmpty();
		assertThat(error(activities.an, base + "/departments/" + support + "/report?" + range))
			.isEqualTo("403 FORBIDDEN");
		assertThat(error(activities.binh, report + "?" + range)).isEqualTo("403 FORBIDDEN");
		assertThat(error(activities.binh, base + "/departments/" + UUID.randomUUID() + "/report?" + range))
			.isEqualTo("404 DEPARTMENT_NOT_FOUND");
		assertThat(error(activities.an, report + "?period=YEAR")).isEqualTo("400 VALIDATION");
		assertThat(error(activities.an, report + "/export?format=docx&" + range)).isEqualTo("400 VALIDATION");
		Session outsider = signUp("stat-outsider-" + UUID.randomUUID() + "@example.com", "Hoàng Người Ngoài");
		assertThat(error(outsider, base + "/report-departments")).isEqualTo("403 NOT_A_MEMBER");
		assertThat(error(outsider, "/clubs/" + UUID.randomUUID() + "/report-departments"))
			.isEqualTo("404 CLUB_NOT_FOUND");
		String otherClub = created(outsider, "/clubs", """
			{"name": "CLB Khác %s", "shortName": "CK", "field": "Học thuật", "description": "Câu lạc bộ đối chiếu."}
			""".formatted(UUID.randomUUID().toString().substring(0, 8)));
		String foreign = created(outsider, "/clubs/" + otherClub + "/departments", """
			{"name": "Nội dung", "description": ""}
			""");
		assertThat(error(activities.president, base + "/departments/" + foreign + "/report?" + range))
			.isEqualTo("404 DEPARTMENT_NOT_FOUND");
		ok(activities.president, "POST", base + "/departments/" + support + "/transitions", """
			{"action": "CLOSE", "reason": "Sáp nhập hai ban", "version": 0}
			""");
		assertThat(departmentNames(activities.president, base)).containsExactly("Nội dung");
		assertThat(ok(activities.president, "GET", base + "/departments/" + support + "/report?" + range, null)
			.path("rows").size()).isZero();
		assertThat(exportAudits(club)).isZero();

		HttpResponse<byte[]> sheet = activities.an.download(report + "/export?format=xlsx&" + range);
		assertThat(sheet.statusCode()).isEqualTo(200);
		assertThat(sheet.headers().firstValue("Content-Disposition").orElseThrow()).contains("bao-cao-ban-noi-dung-");
		assertThat(ExportReader.table(sheet.body(), "Thành viên").subList(1, 3)).containsExactly(
			List.of("Nguyễn Văn An", "Chính thức", "Trưởng ban", "1", "1", "2", "1", "2", "0", "0", "1", "67%"),
			List.of("Đỗ Thị Bình", "Chính thức", "", "0", "0", "0", "0", "0", "1", "0", "0", "100%"));
		HttpResponse<byte[]> document = activities.president.download(report + "/export?format=pdf&" + range);
		assertThat(document.statusCode()).isEqualTo(200);
		assertThat(document.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/pdf");
		assertThat(new String(document.body(), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
		assertThat(exportAudits(club)).isEqualTo(2);
	}

	private List<String> departmentNames(Session session, String base) throws Exception {
		List<String> names = new ArrayList<>();
		ok(session, "GET", base + "/report-departments", null).forEach(row -> names.add(row.path("name").asString()));
		return names;
	}

	private void addPendingEventMoney(Activities activities) {
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		UUID fund = jdbcTemplate.queryForObject("SELECT id FROM fund WHERE event_id = ?", UUID.class,
			UUID.fromString(activities.eventId));
		transact(activities, fund, null, "EXPENSE", "OUT", 40_000, "FOOD", today, "PROPOSED");
		transact(activities, fund, null, "EXPENSE", "OUT", 10_000, "PRINTING", today, "PROPOSED");
		jdbcTemplate.update(INSERT_ADVANCE, UUID.fromString(activities.clubId), fund, accountId(activities.an),
			today.plusDays(7));
	}

	private void addGuests(Activities activities) {
		UUID eventId = UUID.fromString(activities.eventId);
		UUID club = UUID.fromString(activities.clubId);
		for (String status : List.of("CONFIRMED", "WAITLISTED", "CANCELLED")) {
			UUID registration = UUID.randomUUID();
			jdbcTemplate.update(INSERT_GUEST, registration, eventId, club, registration + "@example.com",
				registration.toString(), status);
			if (!status.equals("WAITLISTED")) {
				activities.eventDays.forEach(day -> jdbcTemplate.update(INSERT_CHECK_IN, eventId, club, day, registration,
					accountId(activities.president)));
			}
		}
	}

	private void addSubcommitteeTasks(Activities activities) throws Exception {
		UUID subcommittee = jdbcTemplate.queryForObject("SELECT id FROM event_subcommittee WHERE event_id = ?",
			UUID.class, UUID.fromString(activities.eventId));
		String overdue = planTask(activities, "Mượn lều");
		makeOverdue(overdue);
		String cancelled = planTask(activities, "Thuê loa");
		jdbcTemplate.update("UPDATE club_task SET status = 'CANCELLED' WHERE id = ?", UUID.fromString(cancelled));
		for (String task : List.of(runTask(activities, "Chuẩn bị nước", false), planTask(activities, "Dựng trại"),
			overdue, cancelled)) {
			jdbcTemplate.update("UPDATE club_task SET scope_type = 'SUBCOMMITTEE', scope_id = ? WHERE id = ?",
				subcommittee, UUID.fromString(task));
		}
		jdbcTemplate.update("UPDATE club_task SET scope_type = 'EVENT', scope_id = ? WHERE id = ?",
			UUID.fromString(activities.eventId), UUID.fromString(planTask(activities, "Họp tổng kết")));
	}

	private void openDues(Activities activities, LocalDate dueOn) throws Exception {
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		appointTreasurer(activities);
		String campaigns = "/clubs/" + activities.clubId + "/dues-campaigns";
		String items = campaigns + "/" + created(activities.binh, campaigns, """
			{"name": "Học kỳ 1", "amount": 50000, "dueOn": "%s", "exemptions": []}
			""".formatted(dueOn)) + "/items";
		JsonNode page = ok(activities.binh, "GET", items, null);
		String anId = accountId(activities.an).toString();
		for (JsonNode item : page.path("content")) {
			if (item.path("member").path("id").asString().equals(anId)) {
				String payment = "{\"amount\": 20000, \"paidOn\": \"%s\", \"version\": %d}".formatted(today,
					item.path("version").asLong());
				assertThat(activities.binh.send("POST", items + "/" + item.path("id").asString() + "/payments", payment)
					.statusCode()).isBetween(200, 201);
			}
		}
	}

	private UUID appointTreasurer(Activities activities) {
		UUID club = UUID.fromString(activities.clubId);
		UUID treasurerId = accountId(activities.binh);
		return positionRepository.saveAndFlush(TestPositionFixtures.standing(fixtureJdbc, fixtureRoles, fixtureTerms,
			club, treasurerId, PositionRole.TREASURER, ScopeType.CLUB, club, LocalDate.now(ClockConfig.ZONE))).getId();
	}

	private void addSessionsOutsideTheReport(Activities activities) throws Exception {
		Instant now = Instant.now();
		planSession(activities, "Chưa bắt đầu", now.plus(Duration.ofMinutes(10)));
		UUID cancelled = UUID.fromString(planSession(activities, "Đã hủy", now.plus(Duration.ofMinutes(10))));
		jdbcTemplate.update("UPDATE club_session SET start_at = ?, end_at = ?, cancelled_at = ? WHERE id = ?",
			Timestamp.from(now.minus(Duration.ofHours(2))), Timestamp.from(now.minus(Duration.ofHours(1))),
			Timestamp.from(now), cancelled);
		UUID older = UUID.fromString(planSession(activities, "Trước kỳ", now.plus(Duration.ofMinutes(10))));
		jdbcTemplate.update("UPDATE club_session SET start_at = ?, end_at = ? WHERE id = ?",
			Timestamp.from(now.minus(Duration.ofDays(10))), Timestamp.from(now.minus(Duration.ofDays(9))), older);
	}

	private String planSession(Activities activities, String title, Instant startAt) throws Exception {
		return created(activities.president, "/clubs/" + activities.clubId + "/sessions", """
			{"scopeType": "CLUB", "departmentId": null, "title": "%s", "description": "",
			 "startAt": "%s", "endAt": "%s", "location": "Phòng B201", "capacity": null, "registrationDeadline": null}
			""".formatted(title, startAt, startAt.plus(Duration.ofHours(2))));
	}

	private void runFinance(Activities activities) throws Exception {
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		UUID general = UUID.fromString(ok(activities.president, "GET", "/clubs/" + activities.clubId + "/funds", null)
			.path("content").get(0).path("id").asString());
		UUID eventFund = UUID.fromString(ok(activities.president, "GET",
			"/clubs/" + activities.clubId + "/events/" + activities.eventId, null).path("fundId").asString());
		transact(activities, general, null, "INCOME", "IN", 500_000, "SPONSORSHIP", today, "POSTED");
		transact(activities, general, null, "EXPENSE", "OUT", 200_000, "EQUIPMENT", today.minusDays(1), "POSTED");
		transact(activities, general, null, "INCOME", "IN", 50_000, "OTHER_INCOME", today.minusDays(20), "POSTED");
		transact(activities, general, null, "EXPENSE", "OUT", 70_000, "FOOD", today, "PROPOSED");
		transact(activities, eventFund, null, "INCOME", "IN", 300_000, "EVENT_REVENUE", today, "POSTED");
		transact(activities, eventFund, general, "TRANSFER", "OUT", 100_000, "FUND_TRANSFER", today, "POSTED");
	}

	private void transact(Activities activities, UUID fundId, UUID targetId, String type, String direction, long amount,
		String category, LocalDate day, String status) {
		jdbcTemplate.update(INSERT_TRANSACTION, UUID.fromString(activities.clubId), fundId, targetId, type, direction,
			amount, category, day, status, accountId(activities.president), day);
	}

	private void runAssets(Activities activities) throws Exception {
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		String club = "/clubs/" + activities.clubId;
		String assetId = created(activities.president, club + "/assets", """
			{"name": "Đàn guitar", "category": "INSTRUMENT", "unitValue": 1200000, "location": "Phòng A101",
			 "custodianId": null, "note": "", "quantities": {"good": 3, "damaged": 0, "lost": 0, "disposed": 0}}
			""");
		String unpricedId = created(activities.president, club + "/assets", """
			{"name": "Băng rôn", "category": "OTHER", "unitValue": null, "location": "Phòng A101",
			 "custodianId": null, "note": "", "quantities": {"good": 4, "damaged": 0, "lost": 0, "disposed": 0}}
			""");
		String refusedLoan = requestLoan(activities, unpricedId, 1);
		ok(activities.president, "POST", club + "/asset-loans/" + refusedLoan + "/rejection",
			"{\"reason\": \"Đang cần dùng cho sự kiện\", \"version\": 0}");
		String overdueLoan = borrow(activities, assetId, 2);
		jdbcTemplate.update("UPDATE asset_loan SET borrow_on = ?, due_on = ? WHERE id = ?", today.minusDays(3),
			today.minusDays(1), UUID.fromString(overdueLoan));
		String brokenLoan = borrow(activities, assetId, 1);
		ok(activities.president, "POST", club + "/asset-loans/" + brokenLoan + "/return", """
			{"good": 0, "damaged": 1, "lost": 0, "note": "Đứt dây",
			 "incident": {"resolution": "REPAIR", "resolutionNote": "Mang đi sửa", "photoIds": []}, "version": 1}
			""");
	}

	private String borrow(Activities activities, String assetId, int quantity) throws Exception {
		String loanId = requestLoan(activities, assetId, quantity);
		ok(activities.president, "POST", "/clubs/" + activities.clubId + "/asset-loans/" + loanId + "/approval",
			"{\"version\": 0}");
		return loanId;
	}

	private String requestLoan(Activities activities, String assetId, int quantity) throws Exception {
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		return created(activities.president, "/clubs/" + activities.clubId + "/assets/" + assetId + "/loans", """
			{"quantity": %d, "purpose": "Tập luyện", "borrowOn": "%s", "dueOn": "%s"}
			""".formatted(quantity, today, today.plusDays(5)));
	}

	private long exportAudits(UUID clubId) {
		return jdbcTemplate.queryForObject(
			"SELECT count(*) FROM audit_log WHERE club_id = ? AND action = 'EXPORT_REPORT'", Long.class, clubId);
	}

	private String error(Session session, String path) throws Exception {
		HttpResponse<String> response = session.send("GET", path, null);
		return response.statusCode() + " " + json(response).path("code").asString();
	}

	private static List<Long> numbers(JsonNode node, String... fields) {
		return Arrays.stream(fields).map(field -> node.path(field).asLong()).toList();
	}

	private Activities runActivities() throws Exception {
		Activities activities = new Activities();
		String marker = UUID.randomUUID().toString().substring(0, 8);
		activities.president = signUp("stat-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		activities.an = signUp("stat-an-" + marker + "@example.com", "Nguyễn Văn An");
		activities.binh = signUp("stat-binh-" + marker + "@example.com", "Đỗ Thị Bình");
		activities.clubId = created(activities.president, "/clubs", """
			{"name": "CLB Báo cáo %s", "shortName": "BC", "field": "Học thuật", "description": "Câu lạc bộ thử số liệu."}
			""".formatted(marker));
		UUID club = UUID.fromString(activities.clubId);
		join(club, activities.an);
		join(club, activities.binh);
		ok(activities.president, "PUT", "/clubs/" + activities.clubId + "/contribution-rules", RULES);
		runSession(activities);
		activities.taskId = runTask(activities, "Viết kế hoạch", false);
		runTask(activities, "Đặt áo", true);
		runEvent(activities);
		return activities;
	}

	private void runSession(Activities activities) throws Exception {
		Instant startAt = Instant.now().plus(Duration.ofMinutes(5));
		String sessions = "/clubs/" + activities.clubId + "/sessions";
		activities.sessionId = planSession(activities, "Sinh hoạt định kỳ", startAt);
		String attendance = sessions + "/" + activities.sessionId + "/attendance";
		ok(activities.president, "PUT", attendance + "/records/" + accountId(activities.an), """
			{"status": "PRESENT", "version": 0}
			""");
		close(activities.president, attendance, null);
		ok(activities.president, "PUT", attendance + "/records/" + accountId(activities.binh), """
			{"status": "LATE", "version": 1, "reason": "Đến muộn nhưng chưa ghi"}
			""");
		Instant heldAt = LocalDate.now(ClockConfig.ZONE).atStartOfDay(ClockConfig.ZONE).toInstant();
		jdbcTemplate.update("UPDATE club_session SET start_at = ?, end_at = ? WHERE id = ?", Timestamp.from(heldAt),
			Timestamp.from(heldAt.plus(Duration.ofHours(2))), UUID.fromString(activities.sessionId));
	}

	private String runTask(Activities activities, String title, boolean late) throws Exception {
		String tasks = "/clubs/" + activities.clubId + "/tasks";
		String taskId = planTask(activities, title);
		transition(activities.an, tasks + "/" + taskId, "\"action\": \"START\"");
		transition(activities.an, tasks + "/" + taskId, "\"action\": \"SUBMIT\", \"note\": \"Đã xong phần việc\"");
		if (late) {
			makeOverdue(taskId);
		}
		transition(activities.president, tasks + "/" + taskId, "\"action\": \"APPROVE\"");
		return taskId;
	}

	private String planTask(Activities activities, String title) throws Exception {
		Instant startAt = Instant.now();
		return created(activities.president, "/clubs/" + activities.clubId + "/tasks", """
			{"scopeType": "CLUB", "scopeId": null, "title": "%s", "description": "", "ownerId": "%s",
			 "collaboratorIds": [], "startAt": "%s", "dueAt": "%s", "prerequisiteIds": [], "priority": "MEDIUM"}
			""".formatted(title, accountId(activities.an), startAt, startAt.plus(Duration.ofDays(2))));
	}

	private void makeOverdue(String taskId) {
		Instant now = Instant.now();
		jdbcTemplate.update("UPDATE club_task SET start_at = ?, due_at = ? WHERE id = ?",
			Timestamp.from(now.minus(Duration.ofDays(3))), Timestamp.from(now.minus(Duration.ofDays(1))),
			UUID.fromString(taskId));
	}

	private void runEvent(Activities activities) throws Exception {
		LocalDate firstDay = LocalDate.now(ClockConfig.ZONE).minusDays(2);
		activities.eventDays = List.of(firstDay, firstDay.plusDays(1));
		Instant startAt = Instant.now().plus(Duration.ofDays(5));
		activities.eventId = created(activities.president, "/clubs/" + activities.clubId + "/events", """
			{"name": "Hội trại", "description": "Hai ngày một đêm", "startAt": "%s", "endAt": "%s",
			 "format": "OFFLINE", "location": "Sân trường", "capacity": 50, "openToGuests": true, "asDraft": false}
			""".formatted(startAt, startAt.plus(Duration.ofHours(3))));
		String event = "/clubs/" + activities.clubId + "/events/" + activities.eventId;
		transition(activities.president, event, "\"action\": \"OPEN_REGISTRATION\"");
		assertThat(activities.an.send("POST", event + "/registrations", null).statusCode()).isEqualTo(201);
		String subcommitteeId = created(activities.president, event + "/subcommittees", """
			{"name": "Hậu cần", "description": "", "quota": 5}
			""");
		ok(activities.president, "POST", event + "/subcommittees/" + subcommitteeId + "/members", """
			{"userId": "%s"}
			""".formatted(accountId(activities.an)));
		jdbcTemplate.update("UPDATE club_event SET start_at = ?, end_at = ? WHERE id = ?",
			Timestamp.from(firstDay.atTime(LocalTime.of(9, 0)).atZone(ClockConfig.ZONE).toInstant()),
			Timestamp.from(firstDay.plusDays(1).atTime(LocalTime.of(17, 0)).atZone(ClockConfig.ZONE).toInstant()),
			UUID.fromString(activities.eventId));
		ok(activities.president, "PUT", event + "/attendance/records/" + accountId(activities.an), """
			{"status": "PRESENT", "version": 0, "day": "%s"}
			""".formatted(firstDay));
		close(activities.president, event + "/attendance", firstDay);
		close(activities.president, event + "/attendance", firstDay.plusDays(1));
		String fundId = ok(activities.president, "GET", event, null).path("fundId").asString();
		UUID treasurer = appointTreasurer(activities);
		transition(activities.binh, "/clubs/" + activities.clubId + "/funds/" + fundId, "\"action\": \"SETTLE\"");
		jdbcTemplate.update("DELETE FROM position_assignment WHERE id = ?", treasurer);
		transition(activities.president, event, "\"action\": \"CLOSE\"");
	}

	private void close(Session session, String attendance, LocalDate day) throws Exception {
		JsonNode sheet = ok(session, "GET", attendance + (day == null ? "" : "?day=" + day), null);
		ok(session, "POST", attendance + "/transitions", """
			{"action": "CLOSE", "version": %d, "day": %s}
			""".formatted(sheet.path("version").asLong(), day == null ? "null" : "\"" + day + "\""));
	}

	private void transition(Session session, String resource, String fields) throws Exception {
		long version = ok(session, "GET", resource, null).path("version").asLong();
		ok(session, "POST", resource + "/transitions", "{%s, \"version\": %d}".formatted(fields, version));
	}

	private JsonNode contributions(Session session, String clubId) throws Exception {
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		return ok(session, "GET", "/me/contributions?clubId=" + clubId + "&period=CUSTOM&from=" + today.minusDays(3)
			+ "&to=" + today, null);
	}

	private static List<String> totals(JsonNode summary) {
		List<String> totals = new ArrayList<>();
		summary.path("bySource").forEach(row -> totals.add(row.path("source").asString() + " "
			+ row.path("points").asLong() + "/" + row.path("count").asLong()));
		return totals;
	}

	private String created(Session session, String path, String body) throws Exception {
		HttpResponse<String> response = session.send("POST", path, body);
		assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
		return json(response).path("id").asString();
	}

	private JsonNode ok(Session session, String method, String path, String body) throws Exception {
		HttpResponse<String> response = session.send(method, path, body);
		assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(200);
		return json(response);
	}

	private UUID accountId(Session session) {
		return accountRepository.findByEmailIgnoreCase(session.email).orElseThrow().getId();
	}

	private void join(UUID clubId, Session session) {
		membershipRepository.saveAndFlush(
			Membership.founder(clubId, accountId(session), LocalDate.now(ClockConfig.ZONE).minusDays(30)));
	}

	private Session signUp(String email, String fullName) throws Exception {
		Session session = new Session(email);
		session.send("GET", "/me", null);
		String credentials = """
			{"fullName": "%s", "email": "%s", "password": "matkhau123", %s}
			""".formatted(fullName, email, StudentFixtures.fields(email));
		assertThat(session.send("POST", "/auth/register", credentials).statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		assertThat(session.send("POST", "/auth/login", credentials).statusCode()).isEqualTo(200);
		return session;
	}

	private JsonNode json(HttpResponse<String> response) {
		return jsonMapper.readTree(response.body());
	}

	private static final class Activities {
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

		private Session president;

		private Session an;

		private Session binh;

		private String clubId;

		private String sessionId;

		private String taskId;

		private String eventId;

		private List<LocalDate> eventDays;

	}

	private final class Session {
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

		private final String email;

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		Session(String email) {
			this.email = email;
		}

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			HttpRequest.Builder request = request(path).header("Content-Type", "application/json")
				.method(method, body == null
					? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(body));
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<byte[]> download(String path) throws Exception {
			return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
		}

		HttpRequest.Builder request(String path) {
			HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1"
				+ path));
			cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
				.map(HttpCookie::getValue)
				.findFirst()
				.ifPresent(token -> request.header("X-XSRF-TOKEN", token));
			return request;
		}

	}

}

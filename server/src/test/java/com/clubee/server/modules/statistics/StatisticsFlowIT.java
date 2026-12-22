package com.clubee.server.modules.statistics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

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
		activities.sessionId = created(activities.president, sessions, """
			{"scopeType": "CLUB", "departmentId": null, "title": "Sinh hoạt định kỳ", "description": "",
			 "startAt": "%s", "endAt": "%s", "location": "Phòng B201", "capacity": null, "registrationDeadline": null}
			""".formatted(startAt, startAt.plus(Duration.ofHours(2))));
		String attendance = sessions + "/" + activities.sessionId + "/attendance";
		ok(activities.president, "PUT", attendance + "/records/" + accountId(activities.an), """
			{"status": "PRESENT", "version": 0}
			""");
		close(activities.president, attendance, null);
		ok(activities.president, "PUT", attendance + "/records/" + accountId(activities.binh), """
			{"status": "LATE", "version": 1, "reason": "Đến muộn nhưng chưa ghi"}
			""");
	}

	private String runTask(Activities activities, String title, boolean late) throws Exception {
		Instant startAt = Instant.now();
		String tasks = "/clubs/" + activities.clubId + "/tasks";
		String taskId = created(activities.president, tasks, """
			{"scopeType": "CLUB", "scopeId": null, "title": "%s", "description": "", "ownerId": "%s",
			 "collaboratorIds": [], "startAt": "%s", "dueAt": "%s", "prerequisiteIds": [], "priority": "MEDIUM"}
			""".formatted(title, accountId(activities.an), startAt, startAt.plus(Duration.ofDays(2))));
		transition(activities.an, tasks + "/" + taskId, "\"action\": \"START\"");
		transition(activities.an, tasks + "/" + taskId, "\"action\": \"SUBMIT\", \"note\": \"Đã xong phần việc\"");
		if (late) {
			jdbcTemplate.update("UPDATE club_task SET start_at = ?, due_at = ? WHERE id = ?",
				Timestamp.from(startAt.minus(Duration.ofDays(3))), Timestamp.from(startAt.minus(Duration.ofDays(1))),
				UUID.fromString(taskId));
		}
		transition(activities.president, tasks + "/" + taskId, "\"action\": \"APPROVE\"");
		return taskId;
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
			{"fullName": "%s", "email": "%s", "password": "matkhau123"}
			""".formatted(fullName, email);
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

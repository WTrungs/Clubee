package com.clubee.server.modules.task;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.export.ExportedSheet;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.task.service.TaskDeadlineScheduler;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class TaskFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private TaskDeadlineScheduler deadlineScheduler;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void taskLifecycleCommentWorkloadTimelineAndMyTasksFlow() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String email = "task-founder-" + marker + "@example.com";
		Session founder = signUp(email);
		UUID founderId = accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();

		HttpResponse<String> clubRes = founder.send("POST", "/clubs", """
			{"name": "CLB Công việc %s", "shortName": "CV", "field": "Kỹ thuật", "description": "CLB kỹ thuật sinh viên."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		Instant startAt = Instant.now();
		Instant dueAt = startAt.plus(Duration.ofDays(4));
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/tasks", """
			{
				"scopeType": "CLUB",
				"scopeId": null,
				"title": "Chuẩn bị kế hoạch học kỳ %s",
				"description": "Tổng hợp lịch sinh hoạt và sự kiện",
				"ownerId": "%s",
				"collaboratorIds": [],
				"startAt": "%s",
				"dueAt": "%s",
				"prerequisiteIds": [],
				"priority": "HIGH"
			}
			""".formatted(marker, founderId, startAt, dueAt));
		assertThat(created.statusCode()).isEqualTo(201);
		String taskId = json(created).path("id").asString();
		long version = json(created).path("version").asLong();

		HttpResponse<String> commentRes = founder.send("POST", "/clubs/" + clubId + "/tasks/" + taskId + "/comments", """
			{"body": "Đã bắt đầu thu thập thông tin các ban", "attachmentIds": []}
			""");
		assertThat(commentRes.statusCode()).isEqualTo(201);
		String commentId = json(commentRes).path("id").asString();

		HttpResponse<String> hideRes = founder.send("POST",
			"/clubs/" + clubId + "/tasks/" + taskId + "/comments/" + commentId + "/hiding", null);
		assertThat(hideRes.statusCode()).isEqualTo(200);
		assertThat(json(hideRes).path("hidden").isNull()).isFalse();
		assertThat(json(hideRes).path("body").isNull()).isTrue();

		HttpResponse<String> started = founder.send("POST", "/clubs/" + clubId + "/tasks/" + taskId + "/transitions", """
			{"action": "START", "version": %d}
			""".formatted(version));
		assertThat(started.statusCode()).isEqualTo(200);
		assertThat(json(started).path("status").asString()).isEqualTo("IN_PROGRESS");

		HttpResponse<String> workload = founder.send("GET", "/clubs/" + clubId + "/workload?scopeType=CLUB", null);
		assertThat(workload.statusCode()).isEqualTo(200);
		assertThat(json(workload).path("rows").get(0).path("open").asInt()).isEqualTo(1);

		HttpResponse<String> timeline = founder.send("GET", "/clubs/" + clubId + "/task-timeline?scopeType=CLUB", null);
		assertThat(timeline.statusCode()).isEqualTo(200);
		assertThat(json(timeline).path("tasks").size()).isGreaterThanOrEqualTo(1);

		HttpResponse<String> myTasks = founder.send("GET", "/me/tasks", null);
		assertThat(myTasks.statusCode()).isEqualTo(200);
		assertThat(json(myTasks).path("totalElements").asInt()).isGreaterThanOrEqualTo(1);
	}

	@Test
	void timelineIsDownloadedWithColouredDaysAndLogged() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String email = "task-export-" + marker + "@example.com";
		Session founder = signUp(email);
		UUID founderId = accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
		HttpResponse<String> club = founder.send("POST", "/clubs", """
			{"name": "CLB Timeline %s", "shortName": "TL", "field": "Kỹ thuật", "description": "CLB sinh viên."}
			""".formatted(marker));
		String clubId = json(club).path("id").asString();
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		Instant startAt = today.plusDays(1).atTime(9, 0).atZone(ClockConfig.ZONE).toInstant();
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/tasks", """
			{
				"scopeType": "CLUB", "scopeId": null, "title": "In vé mời", "description": "In vé cho khách",
				"ownerId": "%s", "collaboratorIds": [], "startAt": "%s", "dueAt": "%s", "prerequisiteIds": [],
				"priority": "HIGH"
			}
			""".formatted(founderId, startAt, startAt.plus(Duration.ofDays(1))));
		assertThat(created.statusCode()).isEqualTo(201);
		String base = "/clubs/" + clubId + "/task-timeline/export?from=" + today + "&to=" + today.plusDays(3);

		HttpResponse<byte[]> file = founder.download(base + "&format=xlsx");
		assertThat(file.statusCode()).isEqualTo(200);
		assertThat(file.headers().firstValue("Content-Disposition").orElseThrow()).contains("timeline-cong-viec-");
		ExportedSheet sheet = ExportedSheet.read(file.body());
		assertThat(sheet.heading()).contains("Bộ lọc: Còn làm", "CLB Timeline " + marker + " · Toàn CLB");
		assertThat(sheet.header()).hasSize(11);
		assertThat(sheet.rows()).singleElement().satisfies(row ->
			assertThat(row).startsWith("In vé mời", "Toàn CLB", "Nguyễn Công Việc", "Mới giao"));
		assertThat(sheet.fillsOfRow(0).subList(7, 11)).containsExactly("", "BFDBFE", "BFDBFE", "");
		assertThat(ExportedSheet.read(founder.download(base + "&format=xlsx&status=DONE").body()).rows()).isEmpty();

		HttpResponse<String> pdf = founder.send("GET", base + "&format=pdf", null);
		assertThat(pdf.statusCode()).isEqualTo(400);
		assertThat(json(pdf).path("errors").get(0).path("field").asString()).isEqualTo("format");
		JsonNode logs = json(founder.send("GET", "/clubs/" + clubId + "/audit-logs?objectType=CLUB", null))
			.path("content");
		assertThat(logs.size()).isEqualTo(2);
		assertThat(logs.get(1).toString()).contains("EXPORT_REPORT", "Timeline công việc Toàn CLB");
		assertThat(logs.get(1).path("after").path("rows").asInt()).isEqualTo(1);
	}

	@Test
	void deadlinesAreReportedOncePerDueDate() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String memberEmail = "task-member-" + marker + "@example.com";
		Session founder = signUp("task-deadline-" + marker + "@example.com");
		Session member = signUp(memberEmail);
		String clubId = json(founder.send("POST", "/clubs", """
			{"name": "CLB Nhắc hạn %s", "shortName": "NH", "field": "Kỹ thuật", "description": "CLB sinh viên."}
			""".formatted(marker))).path("id").asString();
		UUID memberId = accountRepository.findByEmailIgnoreCase(memberEmail).orElseThrow().getId();
		membershipRepository.saveAndFlush(
			Membership.founder(UUID.fromString(clubId), memberId, LocalDate.now(ClockConfig.ZONE)));
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/tasks", """
			{
				"scopeType": "CLUB", "scopeId": null, "title": "Thuê loa", "description": "Thuê loa cho đêm nhạc",
				"ownerId": "%s", "collaboratorIds": [], "startAt": "%s", "dueAt": "%s", "prerequisiteIds": [],
				"priority": "HIGH"
			}
			""".formatted(memberId, now.minus(Duration.ofDays(1)), now.plus(Duration.ofDays(5))));
		assertThat(created.statusCode()).isEqualTo(201);
		String taskPath = "/clubs/" + clubId + "/tasks/" + json(created).path("id").asString();
		UUID taskId = UUID.fromString(json(created).path("id").asString());
		assertThat(founder.send("POST", taskPath + "/comments", """
			{"body": "Nhớ hỏi giá hai nơi", "attachmentIds": []}
			""").statusCode()).isEqualTo(201);
		deadlineScheduler.sweep();
		assertThat(titlesOf(member)).containsExactly("Nguyễn Công Việc bình luận: Thuê loa",
			"Bạn được giao việc: Thuê loa");
		long version = json(founder.send("GET", taskPath, null)).path("version").asLong();

		moveDue(taskId, now.plusSeconds(600));
		assertThat(json(member.send("GET", taskPath, null)).path("dueSoon").asBoolean()).isTrue();
		deadlineScheduler.sweep();
		deadlineScheduler.sweep();
		assertThat(titlesOf(member)).filteredOn("Việc sắp đến hạn: Thuê loa"::equals).hasSize(1);
		assertThat(titlesOf(founder)).isEmpty();

		moveDue(taskId, now.minusSeconds(600));
		deadlineScheduler.sweep();
		deadlineScheduler.sweep();
		assertThat(titlesOf(member)).filteredOn("Việc quá hạn: Thuê loa"::equals).hasSize(1);
		assertThat(titlesOf(founder)).containsExactly("Việc quá hạn: Thuê loa");
		assertThat(json(founder.send("GET", taskPath, null)).path("version").asLong()).isEqualTo(version);

		HttpResponse<String> extended = founder.send("PATCH", taskPath, """
			{"dueAt": "%s", "reason": "Chờ báo giá", "version": %d}
			""".formatted(now.plus(Duration.ofDays(6)), version));
		assertThat(extended.statusCode()).as(extended.body()).isEqualTo(200);
		assertThat(json(founder.send("GET", taskPath, null)).path("version").asLong())
			.isEqualTo(json(extended).path("version").asLong());
		assertThat(titlesOf(member).getFirst()).startsWith("Hạn việc Thuê loa đổi thành ");
		moveDue(taskId, now.minusSeconds(300));
		deadlineScheduler.sweep();
		deadlineScheduler.sweep();
		assertThat(titlesOf(founder)).containsExactly("Việc quá hạn: Thuê loa", "Việc quá hạn: Thuê loa");
		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM task_overdue_record WHERE task_id = ?",
			Integer.class, taskId)).isEqualTo(2);
	}

	private void moveDue(UUID taskId, Instant dueAt) {
		assertThat(jdbcTemplate.update("UPDATE club_task SET due_at = ? WHERE id = ?",
			dueAt.atOffset(ZoneOffset.UTC), taskId)).isEqualTo(1);
	}

	private List<String> titlesOf(Session reader) throws Exception {
		List<String> titles = new ArrayList<>();
		json(reader.send("GET", "/me/notifications?size=50&category=TASK", null)).path("content")
			.forEach(item -> titles.add(item.path("title").asString()));
		return titles;
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		HttpResponse<String> register = session.send("POST", "/auth/register", """
			{"fullName": "Nguyễn Công Việc", "email": "%s", "password": "Password123", %s}
			""".formatted(email, StudentFixtures.fields(email)));
		assertThat(register.statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		HttpResponse<String> login = session.send("POST", "/auth/login", """
			{"email": "%s", "password": "Password123"}
			""".formatted(email));
		assertThat(login.statusCode()).isEqualTo(200);
		return session;
	}

	private JsonNode json(HttpResponse<String> response) throws Exception {
		return jsonMapper.readTree(response.body());
	}

	private final class Session {

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			HttpRequest.Builder builder = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1" + path));
			if (body != null) {
				builder.header("Content-Type", "application/json");
				builder.method(method, HttpRequest.BodyPublishers.ofString(body));
			}
			else {
				builder.method(method, HttpRequest.BodyPublishers.noBody());
			}
			String xsrf = xsrfToken();
			if (xsrf != null && !"GET".equals(method)) {
				builder.header("X-XSRF-TOKEN", xsrf);
			}
			return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<byte[]> download(String path) throws Exception {
			return client.send(HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/v1" + path)).build(),
				HttpResponse.BodyHandlers.ofByteArray());
		}

		private String xsrfToken() {
			return cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
				.map(HttpCookie::getValue)
				.findFirst()
				.orElse(null);
		}

	}

}

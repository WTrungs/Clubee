package com.clubee.server.modules.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.common.export.ExportedSheet;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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
class AttendanceFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void createSessionRegisterAbsenceAndCalendarFlow() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("att-founder-" + marker + "@example.com");

		HttpResponse<String> clubRes = founder.send("POST", "/clubs", """
			{"name": "CLB Sinh hoạt %s", "shortName": "SH", "field": "Học thuật", "description": "CLB học thuật sinh viên."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		Instant startAt = Instant.now().plus(Duration.ofDays(3));
		Instant endAt = startAt.plus(Duration.ofHours(2));
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/sessions", """
			{
				"scopeType": "CLUB",
				"departmentId": null,
				"title": "Sinh hoạt định kỳ %s",
				"description": "Chia sẻ kiến thức",
				"startAt": "%s",
				"endAt": "%s",
				"location": "Phòng B201",
				"capacity": 2,
				"registrationDeadline": null
			}
			""".formatted(marker, startAt, endAt));
		assertThat(created.statusCode()).isEqualTo(201);
		String sessionId = json(created).path("id").asString();

		HttpResponse<String> registered = founder.send("POST", "/clubs/" + clubId + "/sessions/" + sessionId + "/registrations", null);
		assertThat(registered.statusCode()).isEqualTo(201);
		assertThat(json(registered).path("myRegistration").path("status").asString()).isEqualTo("CONFIRMED");

		HttpResponse<String> absence = founder.send("POST", "/clubs/" + clubId + "/sessions/" + sessionId + "/absence-requests", """
			{"reason": "Trùng lịch thi cuối kỳ tại trường"}
			""");
		assertThat(absence.statusCode()).isEqualTo(201);
		String absenceId = json(absence).path("myAbsenceRequest").path("id").asString();
		long absenceVersion = json(absence).path("myAbsenceRequest").path("version").asLong();

		HttpResponse<String> withdrawn = founder.send("POST",
			"/clubs/" + clubId + "/sessions/" + sessionId + "/absence-requests/" + absenceId + "/withdrawal",
			"""
			{"version": %d}
			""".formatted(absenceVersion));
		assertThat(withdrawn.statusCode()).isEqualTo(200);
		assertThat(json(withdrawn).path("myAbsenceRequest").isNull()).isTrue();

		LocalDate day = startAt.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
		HttpResponse<String> calendar = founder.send("GET", "/me/calendar?from=" + day.minusDays(1) + "&to=" + day.plusDays(1), null);
		assertThat(calendar.statusCode()).isEqualTo(200);
		assertThat(json(calendar).path("items").size()).isGreaterThanOrEqualTo(1);
	}

	@Test
	void closeAttendanceBlocksQrAndAllowsPostCloseEditWithHistory() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String email = "att-close-" + marker + "@example.com";
		Session founder = signUp(email);
		UUID founderId = accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();

		HttpResponse<String> clubRes = founder.send("POST", "/clubs", """
			{"name": "CLB Điểm danh %s", "shortName": "DD", "field": "Học thuật", "description": "CLB học thuật sinh viên."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		Instant startAt = Instant.now().plus(Duration.ofMinutes(5));
		Instant endAt = startAt.plus(Duration.ofHours(2));
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/sessions", """
			{
				"scopeType": "CLUB",
				"departmentId": null,
				"title": "Buổi chốt điểm danh %s",
				"description": "Kiểm tra chốt điểm danh",
				"startAt": "%s",
				"endAt": "%s",
				"location": "Phòng A101",
				"capacity": null,
				"registrationDeadline": null
			}
			""".formatted(marker, startAt, endAt));
		assertThat(created.statusCode()).isEqualTo(201);
		String sessionId = json(created).path("id").asString();

		HttpResponse<String> sheetBefore = founder.send("GET", "/clubs/" + clubId + "/sessions/" + sessionId + "/attendance", null);
		assertThat(sheetBefore.statusCode()).isEqualTo(200);
		long sheetVersion = json(sheetBefore).path("version").asLong();
		assertThat(json(sheetBefore).path("counts").path("unmarked").asInt()).isEqualTo(1);

		HttpResponse<String> closed = founder.send("POST", "/clubs/" + clubId + "/sessions/" + sessionId + "/attendance/transitions", """
			{"action": "CLOSE", "version": %d}
			""".formatted(sheetVersion));
		assertThat(closed.statusCode()).isEqualTo(200);
		JsonNode closedJson = json(closed);
		assertThat(closedJson.path("closedAt").isNull()).isFalse();
		assertThat(closedJson.path("counts").path("absent").asInt()).isEqualTo(1);

		HttpResponse<String> qrAfterClose = founder.send("GET", "/clubs/" + clubId + "/sessions/" + sessionId + "/attendance/code", null);
		assertThat(qrAfterClose.statusCode()).isEqualTo(422);
		assertThat(json(qrAfterClose).path("code").asString()).isEqualTo("ATTENDANCE_CLOSED");

		HttpResponse<String> edited = founder.send("PUT",
			"/clubs/" + clubId + "/sessions/" + sessionId + "/attendance/records/" + founderId,
			"""
			{"status": "PRESENT", "version": 1, "reason": "Có mặt đầy đủ nhưng quên điểm danh"}
			""");
		assertThat(edited.statusCode()).isEqualTo(200);
		JsonNode editedJson = json(edited);
		assertThat(editedJson.path("record").path("status").asString()).isEqualTo("PRESENT");
		assertThat(editedJson.path("record").path("changes").size()).isEqualTo(1);
		assertThat(editedJson.path("record").path("changes").get(0).path("from").asString()).isEqualTo("ABSENT");
		assertThat(editedJson.path("record").path("changes").get(0).path("to").asString()).isEqualTo("PRESENT");
	}

	@Test
	void sessionSheetIsDownloadedAndLogged() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String email = "att-export-" + marker + "@example.com";
		Session founder = signUp(email);
		UUID founderId = accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
		String clubId = createClub(founder, "CLB Xuất tệp " + marker);
		Instant startAt = Instant.now().plus(Duration.ofMinutes(5));
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/sessions", """
			{
				"scopeType": "CLUB", "departmentId": null, "title": "Buổi xuất tệp", "description": "",
				"startAt": "%s", "endAt": "%s", "location": "Phòng A101", "capacity": null, "registrationDeadline": null
			}
			""".formatted(startAt, startAt.plus(Duration.ofHours(2))));
		assertThat(created.statusCode()).isEqualTo(201);
		String base = "/clubs/" + clubId + "/sessions/" + json(created).path("id").asString() + "/attendance";
		assertThat(founder.send("PUT", base + "/records/" + founderId, """
			{"status": "PRESENT", "version": 0}
			""").statusCode()).isEqualTo(200);
		JsonNode sheet = json(founder.send("GET", base, null));
		assertThat(sheet.path("allowedActions").toString()).contains("EXPORT");

		HttpResponse<byte[]> xlsx = founder.download(base + "/export?format=xlsx");
		assertThat(xlsx.statusCode()).isEqualTo(200);
		assertThat(xlsx.headers().firstValue("Content-Disposition").orElseThrow())
			.startsWith("attachment; filename=\"diem-danh-buoi-xuat-tep-");
		ExportedSheet open = ExportedSheet.read(xlsx.body());
		assertThat(open.heading()).contains("Danh sách điểm danh: Buổi xuất tệp",
			"CHƯA CHỐT: danh sách có thể còn thay đổi.", "Lọc: Tất cả (1 người)");
		assertThat(open.rows()).singleElement().satisfies(row ->
			assertThat(row).contains("Nguyễn Văn B", "Có mặt", "Ghi tay bởi Nguyễn Văn B"));

		HttpResponse<byte[]> pdf = founder.download(base + "/export?format=pdf&status=ABSENT");
		assertThat(pdf.statusCode()).isEqualTo(200);
		assertThat(new String(pdf.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
		assertThat(founder.send("GET", base + "/export?format=doc&status=LATE", null).statusCode()).isEqualTo(400);
		assertThat(signUp("att-out-" + marker + "@example.com").send("GET", base + "/export?format=xlsx", null).body())
			.contains("NOT_A_MEMBER");

		JsonNode logs = json(founder.send("GET", "/clubs/" + clubId + "/audit-logs?objectType=ATTENDANCE", null))
			.path("content");
		assertThat(logs.size()).isEqualTo(2);
		assertThat(logs.get(0).path("action").asString()).isEqualTo("EXPORT_ATTENDANCE");
		assertThat(logs.get(0).path("after").path("format").asString()).isEqualTo("PDF");
		assertThat(logs.get(0).path("after").path("filters").asString()).isEqualTo("Vắng (có phép và không phép)");
		assertThat(logs.get(0).path("after").path("rows").asInt()).isZero();
		assertThat(logs.get(1).path("after").path("rows").asInt()).isEqualTo(1);
		assertThat(logs.get(1).path("after").path("studentIds").asBoolean(true)).isFalse();
	}

	@Test
	void eventSheetIsDownloadedWithGuests() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String email = "att-event-" + marker + "@example.com";
		Session founder = signUp(email);
		UUID founderId = accountRepository.findByEmailIgnoreCase(email).orElseThrow().getId();
		String clubId = createClub(founder, "CLB Xuất sự kiện " + marker);
		Instant startAt = Instant.now().plus(Duration.ofMinutes(10));
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/events", """
			{
				"name": "Đêm nhạc xuất tệp", "description": "Đêm nhạc cho khách", "startAt": "%s", "endAt": "%s",
				"format": "OFFLINE", "location": "Hội trường lớn", "capacity": 20, "openToGuests": true
			}
			""".formatted(startAt, startAt.plus(Duration.ofDays(1))));
		assertThat(created.statusCode()).isEqualTo(201);
		assertThat(json(created).path("allowedActions").toString()).contains("VIEW_ATTENDANCE");
		String eventId = json(created).path("id").asString();
		String base = "/clubs/" + clubId + "/events/" + eventId;
		assertThat(founder.send("POST", base + "/transitions", """
			{"action": "OPEN_REGISTRATION", "version": %d}
			""".formatted(json(created).path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(founder.send("POST", base + "/registrations", null).statusCode()).isEqualTo(201);
		Session guest = new Session();
		guest.send("GET", "/me", null);
		assertThat(guest.send("POST", "/public/events/" + eventId + "/guest-registrations", """
			{"fullName": "Lê Khách Mời", "email": "guest-%s@example.com", "phone": "0912345678"}
			""".formatted(marker)).statusCode()).isEqualTo(201);
		LocalDate day = startAt.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate();
		assertThat(founder.send("PUT", base + "/attendance/records/" + founderId, """
			{"status": "LATE", "version": 0, "day": "%s"}
			""".formatted(day)).statusCode()).isEqualTo(200);

		HttpResponse<byte[]> xlsx = founder.download(base + "/attendance/export?format=xlsx&day=" + day);
		assertThat(xlsx.statusCode()).isEqualTo(200);
		ExportedSheet sheet = ExportedSheet.read(xlsx.body());
		assertThat(sheet.heading()).anyMatch(line -> line.endsWith("(ngày 1/2)"))
			.contains("Địa điểm: Hội trường lớn", "Lọc: Tất cả (2 người)");
		assertThat(sheet.rows()).extracting(row -> row.get(1) + "|" + row.get(3) + "|" + row.get(6))
			.containsExactly("Nguyễn Văn B|Đi muộn|", "Lê Khách Mời|Chưa điểm danh|Khách mời");
		HttpResponse<String> wrongDay = founder.send(
			"GET", base + "/attendance/export?format=xlsx&day=" + day.plusDays(9), null);
		assertThat(wrongDay.statusCode()).isEqualTo(400);
		assertThat(json(wrongDay).path("errors").get(0).path("field").asString()).isEqualTo("day");

		JsonNode logs = json(founder.send("GET", "/clubs/" + clubId + "/audit-logs?objectType=ATTENDANCE", null))
			.path("content");
		assertThat(logs.size()).isEqualTo(1);
		assertThat(logs.get(0).toString()).contains("EXPORT_ATTENDANCE", "Điểm danh Đêm nhạc xuất tệp ngày");
	}

	@Test
	void sessionNoticesAndClosedAttendanceEditsReachTheMember() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String memberEmail = "att-notice-member-" + marker + "@example.com";
		Session founder = signUp("att-notice-" + marker + "@example.com");
		Session member = signUp(memberEmail);
		UUID memberId = accountRepository.findByEmailIgnoreCase(memberEmail).orElseThrow().getId();
		String clubId = createClub(founder, "CLB Thông báo buổi " + marker);
		membershipRepository.saveAndFlush(
			Membership.founder(UUID.fromString(clubId), memberId, LocalDate.now(ClockConfig.ZONE)));
		Instant startAt = Instant.now().plus(Duration.ofMinutes(10)).truncatedTo(ChronoUnit.SECONDS);
		String schedule = """
			"title": "Tập đàn", "description": "%s", "startAt": "%s", "endAt": "%s", "location": "%s",
			"capacity": null, "registrationDeadline": null
			""";
		Instant endAt = startAt.plus(Duration.ofHours(2));
		JsonNode created = json(founder.send("POST", "/clubs/" + clubId + "/sessions",
			"{\"scopeType\": \"CLUB\", \"departmentId\": null, "
				+ schedule.formatted("", startAt, endAt, "Phòng A") + "}"));
		String base = "/clubs/" + clubId + "/sessions/" + created.path("id").asString();
		assertThat(founder.send("PATCH", base, "{\"version\": %d, ".formatted(created.path("version").asLong())
			+ schedule.formatted("Mang theo đàn", startAt, endAt, "Phòng A") + "}").statusCode()).isEqualTo(200);
		assertThat(titlesOf(member, "SESSION")).containsExactly("Buổi sinh hoạt mới: Tập đàn");
		long version = json(founder.send("GET", base, null)).path("version").asLong();
		JsonNode moved = json(founder.send("PATCH", base, "{\"version\": %d, ".formatted(version)
			+ schedule.formatted("Mang theo đàn", startAt, endAt, "Phòng B") + "}"));
		assertThat(json(founder.send("GET", base, null)).path("version").asLong())
			.isEqualTo(moved.path("version").asLong());
		assertThat(titlesOf(member, "SESSION")).containsExactly(
			"Buổi sinh hoạt đổi giờ hoặc địa điểm: Tập đàn", "Buổi sinh hoạt mới: Tập đàn");

		assertThat(member.send("POST", base + "/absence-requests", """
			{"reason": "Trùng lịch thi cuối kỳ"}
			""").statusCode()).isEqualTo(201);
		assertThat(titlesOf(founder, "SESSION")).containsExactly("Đơn xin phép vắng: Tập đàn");
		JsonNode request = json(founder.send("GET", base + "/absence-requests", null)).get(0);
		JsonNode decided = json(founder.send("POST",
			base + "/absence-requests/" + request.path("id").asString() + "/decision", """
			{"decision": "REJECT", "note": "Buổi này bắt buộc", "version": %d}
			""".formatted(request.path("version").asLong())));
		assertThat(decided.path("status").asString()).isEqualTo("REJECTED");
		assertThat(titlesOf(member, "SESSION").getFirst()).isEqualTo("Đơn xin phép bị từ chối: Tập đàn");

		long sheetVersion = json(founder.send("GET", base + "/attendance", null)).path("version").asLong();
		assertThat(founder.send("POST", base + "/attendance/transitions", """
			{"action": "CLOSE", "version": %d}
			""".formatted(sheetVersion)).statusCode()).isEqualTo(200);
		assertThat(founder.send("PUT", base + "/attendance/records/" + memberId, """
			{"status": "LATE", "version": 1, "reason": "Đến sau 15 phút"}
			""").statusCode()).isEqualTo(200);
		assertThat(titlesOf(member, "SESSION").getFirst()).isEqualTo("Điểm danh của bạn được sửa: Tập đàn");
		String noticeId = json(member.send("GET", "/me/notifications?category=SESSION", null)).path("content").get(0)
			.path("id").asString();
		JsonNode notice = json(member.send("GET", "/me/notifications/" + noticeId, null));
		assertThat(notice.path("body").asString()).isEqualTo("Vắng không phép → Đi muộn. Lý do: Đến sau 15 phút");
		assertThat(notice.path("target").path("type").asString()).isEqualTo("SESSION");

		JsonNode logs = json(founder.send("GET", "/clubs/" + clubId + "/audit-logs?objectType=ATTENDANCE", null))
			.path("content");
		assertThat(logs.size()).isEqualTo(1);
		JsonNode log = logs.get(0);
		assertThat(log.path("action").asString()).isEqualTo("ATTENDANCE_EDIT");
		assertThat(log.path("before").path("status").asString()).isEqualTo("ABSENT");
		assertThat(log.path("after").path("status").asString()).isEqualTo("LATE");
		assertThat(log.path("reason").asString()).isEqualTo("Đến sau 15 phút");
		assertThat(log.toString()).contains("Điểm danh Tập đàn: Nguyễn Văn B");

		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE club_id = ? AND account_id = ?",
			LocalDate.now(ClockConfig.ZONE), UUID.fromString(clubId), memberId);
		assertThat(member.send("GET", "/me/notifications/" + noticeId, null).statusCode()).isEqualTo(403);
	}

	@Test
	void closedEventAttendanceEditIsLoggedWithItsDay() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String memberEmail = "att-day-member-" + marker + "@example.com";
		Session founder = signUp("att-day-" + marker + "@example.com");
		Session member = signUp(memberEmail);
		UUID memberId = accountRepository.findByEmailIgnoreCase(memberEmail).orElseThrow().getId();
		String clubId = createClub(founder, "CLB Sửa sự kiện " + marker);
		membershipRepository.saveAndFlush(
			Membership.founder(UUID.fromString(clubId), memberId, LocalDate.now(ClockConfig.ZONE)));
		Instant startAt = Instant.now().plus(Duration.ofMinutes(10));
		JsonNode event = json(founder.send("POST", "/clubs/" + clubId + "/events", """
			{
				"name": "Đêm nhạc", "description": "Đêm nhạc của CLB", "startAt": "%s", "endAt": "%s",
				"format": "OFFLINE", "location": "Hội trường lớn", "capacity": 20, "openToGuests": false
			}
			""".formatted(startAt, startAt.plus(Duration.ofMinutes(30)))));
		String base = "/clubs/" + clubId + "/events/" + event.path("id").asString();
		LocalDate day = LocalDate.ofInstant(startAt, ClockConfig.ZONE);
		JsonNode sheet = json(founder.send("GET", base + "/attendance?day=" + day, null));
		assertThat(founder.send("POST", base + "/attendance/transitions", """
			{"action": "CLOSE", "version": %d, "day": "%s"}
			""".formatted(sheet.path("version").asLong(), day)).statusCode()).isEqualTo(200);
		assertThat(founder.send("PUT", base + "/attendance/records/" + memberId, """
			{"status": "PRESENT", "version": 0, "day": "%s", "reason": "Quên quét mã"}
			""".formatted(day)).statusCode()).isEqualTo(200);

		assertThat(titlesOf(member, "EVENT")).containsExactly("Điểm danh của bạn được sửa: Đêm nhạc");
		JsonNode log = json(founder.send("GET", "/clubs/" + clubId + "/audit-logs", null)).path("content").get(0);
		assertThat(log.path("action").asString()).isEqualTo("ATTENDANCE_EDIT");
		assertThat(log.path("before").isNull()).isTrue();
		assertThat(log.path("after").path("status").asString()).isEqualTo("PRESENT");
		assertThat(log.toString()).contains("Điểm danh Đêm nhạc ngày " + day + ": Nguyễn Văn B");
	}

	private List<String> titlesOf(Session reader, String category) throws Exception {
		List<String> titles = new ArrayList<>();
		json(reader.send("GET", "/me/notifications?size=50&category=" + category, null)).path("content")
			.forEach(item -> titles.add(item.path("title").asString()));
		return titles;
	}

	private String createClub(Session founder, String name) throws Exception {
		HttpResponse<String> created = founder.send("POST", "/clubs", """
			{"name": "%s", "shortName": "XT", "field": "Học thuật", "description": "CLB học thuật sinh viên."}
			""".formatted(name));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created).path("id").asString();
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		HttpResponse<String> register = session.send("POST", "/auth/register", """
			{"fullName": "Nguyễn Văn B", "email": "%s", "password": "Password123", %s}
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

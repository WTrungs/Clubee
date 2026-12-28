package com.clubee.server.modules.contribution;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.entity.ClubSettingsValues;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import java.io.ByteArrayInputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class ContributionFlowIT {

	private static final String RULES = """
		{"rules": {"attendance": {"PRESENT": 10, "LATE": 5, "EXCUSED": 0, "ABSENT": %d}, "taskDone": 8,
		 "taskLatePenalty": 3, "eventRoles": {"EVENT_LEAD": 20, "SUBCOMMITTEE_LEAD": 15, "MEMBER": 10,
		 "COLLABORATOR": 5}}, "version": %d}
		""";

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private ClubSettingsRepository settingsRepository;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void rulesAdjustmentsTotalsAndLeaderboard() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("kpi-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		Session an = signUp("kpi-an-" + marker + "@example.com", "Nguyễn Văn An");
		Session binh = signUp("kpi-binh-" + marker + "@example.com", "Đỗ Thị Bình");
		Session outsider = signUp("kpi-outsider-" + marker + "@example.com", "Người Ngoài");
		HttpResponse<String> created = president.send("POST", "/clubs", """
			{"name": "CLB Điểm %s", "shortName": "DD", "field": "Học thuật", "description": "Câu lạc bộ thử điểm."}
			""".formatted(marker));
		assertThat(created.statusCode()).isEqualTo(201);
		String clubId = json(created).path("id").asString();
		UUID club = UUID.fromString(clubId);
		join(club, an);
		join(club, binh);
		String base = "/clubs/" + clubId;
		String month = "period=MONTH&key=" + YearMonth.now(ClockConfig.ZONE);

		JsonNode empty = json(an.send("GET", base + "/contribution-rules", null));
		assertThat(empty.path("version").asLong()).isZero();
		assertThat(empty.path("current").isNull()).isTrue();
		assertThat(empty.path("allowedActions").size()).isZero();
		assertThat(json(president.send("GET", base + "/contribution-rules", null)).path("allowedActions").toString())
			.contains("EDIT");
		assertThat(json(an.send("PUT", base + "/contribution-rules", RULES.formatted(-5, 0))).path("code")
			.asString()).isEqualTo("FORBIDDEN");
		JsonNode saved = json(president.send("PUT", base + "/contribution-rules", RULES.formatted(-5, 0)));
		assertThat(saved.path("version").asLong()).isEqualTo(1);
		assertThat(saved.path("rules").path("attendance").path("ABSENT").asInt()).isEqualTo(-5);
		assertThat(saved.path("current").path("createdBy").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(json(president.send("PUT", base + "/contribution-rules", RULES.formatted(-6, 0))).path("code")
			.asString()).isEqualTo("VERSION_CONFLICT");
		HttpResponse<String> invalid = president.send("PUT", base + "/contribution-rules", RULES.formatted(101, 1));
		assertThat(invalid.statusCode()).isEqualTo(400);
		assertThat(json(invalid).path("errors").toString()).contains("attendance.ABSENT");
		assertThat(json(president.send("PUT", base + "/contribution-rules", RULES.formatted(-8, 1)))
			.path("history").size()).isEqualTo(1);

		String anId = accountId(an);
		String binhId = accountId(binh);
		assertThat(json(an.send("POST", base + "/contribution-adjustments", adjustment(binhId, 5))).path("code")
			.asString()).isEqualTo("FORBIDDEN");
		HttpResponse<String> adjusted = president.send("POST", base + "/contribution-adjustments",
			adjustment(anId, 10));
		assertThat(adjusted.statusCode()).isEqualTo(201);
		assertThat(json(adjusted).path("adjustedBy").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(president.send("POST", base + "/contribution-adjustments", adjustment(binhId, 10)).statusCode())
			.isEqualTo(201);
		assertThat(president.send("POST", base + "/contribution-adjustments", adjustment(accountId(outsider), 3))
			.statusCode()).isEqualTo(400);

		JsonNode mine = json(an.send("GET", "/me/contributions?clubId=" + clubId + "&" + month, null));
		assertThat(mine.path("total").asLong()).isEqualTo(10);
		assertThat(mine.path("bySource").get(0).path("source").asString()).isEqualTo("MANUAL");
		assertThat(mine.path("records").get(0).path("reason").asString()).isEqualTo("Hỗ trợ trực sự kiện");
		assertThat(json(outsider.send("GET", "/me/contributions?clubId=" + clubId + "&" + month, null)).path("code")
			.asString()).isEqualTo("NOT_A_MEMBER");
		assertThat(an.send("GET", "/me/contributions?clubId=" + clubId + "&period=MONTH&key=1999-01", null)
			.statusCode()).isEqualTo(400);

		JsonNode page = json(president.send("GET", base + "/contributions?" + month, null));
		assertThat(page.path("totalElements").asInt()).isEqualTo(3);
		assertThat(names(page.path("content"))).containsExactly("Đỗ Thị Bình", "Nguyễn Văn An", "Lê Chủ Nhiệm");
		assertThat(page.path("range").path("label").asString()).startsWith("Tháng ");
		assertThat(names(json(president.send("GET", base + "/contributions?" + month + "&q=do%20thi", null))
			.path("content"))).containsExactly("Đỗ Thị Bình");
		assertThat(json(an.send("GET", base + "/contributions?" + month, null)).path("code").asString())
			.isEqualTo("FORBIDDEN");
		assertThat(json(president.send("GET", base + "/contributions/" + anId + "?" + month, null)).path("total")
			.asLong()).isEqualTo(10);
		JsonNode stranger = json(president.send("GET", base + "/contributions/" + accountId(outsider) + "?" + month,
			null));
		assertThat(stranger.path("code").asString()).isEqualTo("MEMBER_NOT_FOUND");
		assertThat(stranger.path("detail").asString()).isEqualTo("Không tìm thấy thành viên.");

		assertThat(json(an.send("GET", base + "/contribution-leaderboard?" + month, null)).path("code").asString())
			.isEqualTo("LEADERBOARD_DISABLED");
		enableLeaderboard(club);
		JsonNode board = json(an.send("GET", base + "/contribution-leaderboard?" + month, null));
		List<Integer> ranks = new ArrayList<>();
		board.path("rows").forEach(row -> ranks.add(row.path("rank").asInt()));
		assertThat(ranks).containsExactly(1, 1, 3);
		assertThat(board.path("me").path("isMe").asBoolean()).isTrue();
		assertThat(board.path("me").path("rank").asInt()).isEqualTo(1);

		String export = base + "/contribution-report/export?" + month + "&format=";
		assertThat(json(an.send("GET", export + "xlsx", null)).path("code").asString()).isEqualTo("FORBIDDEN");
		HttpResponse<String> badFormat = president.send("GET", export + "csv", null);
		assertThat(badFormat.statusCode()).isEqualTo(400);
		assertThat(json(badFormat).path("errors").toString()).contains("format");
		HttpResponse<byte[]> xlsx = president.download(export + "xlsx");
		assertThat(xlsx.statusCode()).isEqualTo(200);
		assertThat(xlsx.headers().firstValue("Content-Disposition").orElseThrow()).contains("diem-dong-gop-clb-diem-");
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx.body()))) {
			assertThat(workbook.getSheet("Tổng hợp").getRow(4).getCell(0).getNumericCellValue()).isEqualTo(1);
			assertThat(workbook.getSheet("Chi tiết").getLastRowNum()).isEqualTo(5);
		}
		HttpResponse<byte[]> pdf = president.download(export + "pdf");
		assertThat(pdf.headers().firstValue("Content-Type").orElseThrow()).isEqualTo("application/pdf");
		assertThat(new String(pdf.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
	}

	private void enableLeaderboard(UUID clubId) {
		ClubSettings settings = settingsRepository.findByClubId(clubId).orElseThrow();
		ClubSettingsValues values = settings.values();
		settings.change(new ClubSettingsValues(values.probationStep(), true, values.inviteLinkDays(),
			values.registrationCancelHours(), values.rescheduleConfirmHours(), values.attendanceLeadMinutes(),
			values.attendanceQrRotateSeconds(), values.attendanceEditHours(), values.taskReminderDays(),
			values.taskOverloadThreshold(), values.expenseReceiptThreshold(), values.advanceSettleDays(),
			values.semester1Start(), values.semester2Start(), values.summerStart()), null, Instant.now());
		settingsRepository.saveAndFlush(settings);
	}

	private static List<String> names(JsonNode rows) {
		List<String> names = new ArrayList<>();
		rows.forEach(row -> names.add(row.path("person").path("fullName").asString()));
		return names;
	}

	private static String adjustment(String userId, int points) {
		return """
			{"userId": "%s", "points": %d, "reason": "Hỗ trợ trực sự kiện"}
			""".formatted(userId, points);
	}

	private String accountId(Session session) {
		return accountRepository.findByEmailIgnoreCase(session.email).orElseThrow().getId().toString();
	}

	private void join(UUID clubId, Session session) {
		Account account = accountRepository.findByEmailIgnoreCase(session.email).orElseThrow();
		membershipRepository.saveAndFlush(Membership.founder(clubId, account.getId(), LocalDate.now(ClockConfig.ZONE)));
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

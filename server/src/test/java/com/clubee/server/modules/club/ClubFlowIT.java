package com.clubee.server.modules.club;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class ClubFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void createManageAndDissolveClub() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		String name = "CLB Đàn Tranh " + marker;
		Session founder = signUp("founder-" + marker + "@example.com");
		Session outsider = signUp("outsider-" + marker + "@example.com");

		HttpResponse<String> created = founder.send("POST", "/clubs", """
			{"name": "%s", "shortName": "DT", "field": "Nghệ thuật %s", "description": "Học đàn tranh hằng tuần."}
			""".formatted(name, marker));
		assertThat(created.statusCode()).isEqualTo(201);
		JsonNode club = json(created);
		String clubId = club.path("id").asString();
		assertThat(club.path("memberCount").asInt()).isEqualTo(1);
		assertThat(club.path("currentTerm").path("status").asString()).isEqualTo("RUNNING");
		assertThat(club.path("myPositionTitles").get(0).asString()).isEqualTo("Chủ nhiệm");
		assertThat(club.path("lastStatusChange").isNull()).isTrue();

		JsonNode membership = json(founder.send("GET", "/me", null)).path("memberships").get(0);
		assertThat(membership.path("clubId").asString()).isEqualTo(clubId);
		assertThat(membership.path("memberStatus").asString()).isEqualTo("ACTIVE");
		assertThat(membership.path("clubStatus").asString()).isEqualTo("ACTIVE");

		String keyword = "?q=" + URLEncoder.encode("dan tranh " + marker, StandardCharsets.UTF_8);
		JsonNode directory = json(outsider.send("GET", "/clubs" + keyword, null));
		assertThat(directory.path("totalElements").asInt()).isEqualTo(1);
		assertThat(directory.path("content").get(0).path("allowedActions").get(0).asString())
			.isEqualTo("REQUEST_TO_JOIN");
		assertThat(json(anonymous("/public/clubs" + keyword)).path("totalElements").asInt()).isEqualTo(1);
		assertThat(anonymous("/public/clubs/" + clubId).statusCode()).isEqualTo(200);
		assertThat(anonymous("/public/club-fields").body()).contains(marker);

		for (String path : List.of("/clubs/" + clubId, "/clubs/" + clubId + "/settings")) {
			HttpResponse<String> denied = outsider.send("GET", path, null);
			assertThat(denied.statusCode()).isEqualTo(403);
			assertThat(json(denied).path("code").asString()).isEqualTo("NOT_A_MEMBER");
		}

		String profile = """
			{"name": "%s", "shortName": "DT", "field": "Nghệ thuật", "description": "Học đàn tranh hằng tuần.",
			 "contactEmail": "dt@example.com", "contactPhone": null, "contactUrl": null, "rules": "Đi đúng giờ.",
			 "collectsStudentId": true, "version": %d}
			""";
		long version = club.path("version").asLong();
		JsonNode updated = json(founder.send("PATCH", "/clubs/" + clubId, profile.formatted(name, version)));
		assertThat(updated.path("rules").asString()).isEqualTo("Đi đúng giờ.");
		assertThat(updated.path("version").asLong()).isEqualTo(version + 1);
		assertThat(founder.send("PATCH", "/clubs/" + clubId, profile.formatted(name, version)).statusCode())
			.isEqualTo(409);

		JsonNode settings = json(founder.send("GET", "/clubs/" + clubId + "/settings", null));
		HttpResponse<String> invalid = founder.send("PATCH", "/clubs/" + clubId + "/settings",
			settingsBody(0, settings.path("version").asLong()));
		assertThat(invalid.statusCode()).isEqualTo(400);
		assertThat(json(invalid).path("errors").get(0).path("field").asString()).isEqualTo("inviteLinkDays");
		assertThat(json(invalid).path("errors").get(0).path("message").asString())
			.isEqualTo("Hạn liên kết mời từ 1 đến 30 ngày.");
		JsonNode saved = json(founder.send("PATCH", "/clubs/" + clubId + "/settings",
			settingsBody(10, settings.path("version").asLong())));
		assertThat(saved.path("inviteLinkDays").asInt()).isEqualTo(10);
		assertThat(saved.path("version").asLong()).isEqualTo(settings.path("version").asLong() + 1);
		assertThat(saved.path("updatedBy").path("fullName").asString()).isEqualTo("Nguyễn An");

		JsonNode suspended = transition(founder, clubId, "SUSPEND", version + 1);
		assertThat(suspended.path("status").asString()).isEqualTo("SUSPENDED");
		assertThat(suspended.path("lastStatusChange").path("at").asString()).isNotBlank();
		assertThat(anonymous("/public/clubs/" + clubId).statusCode()).isEqualTo(404);
		JsonNode reactivated = transition(founder, clubId, "REACTIVATE", suspended.path("version").asLong());
		JsonNode dissolved = transition(founder, clubId, "DISSOLVE", reactivated.path("version").asLong());
		assertThat(dissolved.path("status").asString()).isEqualTo("DISSOLVED");
		assertThat(dissolved.path("lastStatusChange").path("status").asString()).isEqualTo("DISSOLVED");

		HttpResponse<String> afterDissolve = founder.send("PATCH", "/clubs/" + clubId,
			profile.formatted(name, dissolved.path("version").asLong()));
		assertThat(afterDissolve.statusCode()).isEqualTo(422);
		assertThat(json(afterDissolve).path("code").asString()).isEqualTo("CLUB_DISSOLVED");
		assertThat(json(anonymous("/public/clubs" + keyword)).path("totalElements").asInt()).isZero();
		assertThat(json(outsider.send("GET", "/clubs" + keyword, null)).path("totalElements").asInt()).isZero();
		assertThat(json(founder.send("GET", "/clubs" + keyword, null)).path("totalElements").asInt()).isEqualTo(1);
	}

	@Test
	void listsClubsInVietnameseNameOrder() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("sorter-" + marker + "@example.com");
		for (String prefix : List.of("CLB Võ thuật", "CLB Đàn tranh", "CLB bóng đá", "CLB Âm nhạc")) {
			assertThat(founder.send("POST", "/clubs", """
				{"name": "%s %s", "shortName": "SX", "field": "Khác", "description": "Dùng để kiểm tra thứ tự."}
				""".formatted(prefix, marker)).statusCode()).isEqualTo(201);
		}
		List<String> expected = Stream.of("CLB Âm nhạc", "CLB bóng đá", "CLB Đàn tranh", "CLB Võ thuật")
			.map(prefix -> prefix + " " + marker)
			.toList();

		assertThat(names(json(founder.send("GET", "/clubs?q=" + marker, null)).path("content"), "name"))
			.containsExactlyElementsOf(expected);
		assertThat(names(json(anonymous("/public/clubs?q=" + marker)).path("content"), "name"))
			.containsExactlyElementsOf(expected);
		assertThat(names(json(founder.send("GET", "/me", null)).path("memberships"), "clubName"))
			.containsExactlyElementsOf(expected);
	}

	private static List<String> names(JsonNode rows, String property) {
		return IntStream.range(0, rows.size())
			.mapToObj(index -> rows.get(index).path(property).asString())
			.toList();
	}

	private JsonNode transition(Session session, String clubId, String action, long version) throws Exception {
		HttpResponse<String> response = session.send("POST", "/clubs/" + clubId + "/transitions", """
			{"action": "%s", "reason": "Lý do đủ dài", "version": %d}
			""".formatted(action, version));
		assertThat(response.statusCode()).isEqualTo(200);
		return json(response);
	}

	private static String settingsBody(int inviteLinkDays, long version) {
		return """
			{"probationStep": true, "contributionLeaderboardEnabled": false, "inviteLinkDays": %d,
			 "registrationCancelHours": 24, "rescheduleConfirmHours": 48, "attendanceLeadMinutes": 15,
			 "attendanceQrRotateSeconds": 30, "attendanceEditHours": 48, "taskReminderDays": 1,
			 "taskOverloadThreshold": 5, "expenseReceiptThreshold": 200000, "advanceSettleDays": 14,
			 "semester1Start": "09-01", "semester2Start": "02-01", "summerStart": null, "version": %d}
			""".formatted(inviteLinkDays, version);
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		String credentials = """
			{"fullName": "Nguyễn An", "email": "%s", "password": "matkhau123"}
			""".formatted(email);
		assertThat(session.send("POST", "/auth/register", credentials).statusCode()).isEqualTo(201);
		Account account = accountRepository.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);
		assertThat(session.send("POST", "/auth/login", credentials).statusCode()).isEqualTo(200);
		return session;
	}

	private HttpResponse<String> anonymous(String path) throws Exception {
		return new Session().send("GET", path, null);
	}

	private JsonNode json(HttpResponse<String> response) {
		return jsonMapper.readTree(response.body());
	}

	private final class Session {

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			HttpRequest.Builder request = HttpRequest
				.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
				.header("Content-Type", "application/json")
				.method(method, body == null
					? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(body));
			cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
				.map(HttpCookie::getValue)
				.findFirst()
				.ifPresent(token -> request.header("X-XSRF-TOKEN", token));
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}

	}

}

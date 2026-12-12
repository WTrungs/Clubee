package com.clubee.server.modules.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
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

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		HttpResponse<String> register = session.send("POST", "/auth/register", """
			{"fullName": "Nguyễn Văn B", "email": "%s", "password": "Password123"}
			""".formatted(email));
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

		private String xsrfToken() {
			return cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> "XSRF-TOKEN".equals(cookie.getName()))
				.map(HttpCookie::getValue)
				.findFirst()
				.orElse(null);
		}

	}

}

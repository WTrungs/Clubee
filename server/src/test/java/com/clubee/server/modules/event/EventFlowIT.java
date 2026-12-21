package com.clubee.server.modules.event;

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
class EventFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void eventLifecycleSubcommitteeStaffSignupAndPublicGuestPassFlow() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("evt-founder-" + marker + "@example.com");

		HttpResponse<String> clubRes = founder.send("POST", "/clubs", """
			{"name": "CLB Sự kiện %s", "shortName": "SK", "field": "Văn nghệ", "description": "CLB văn nghệ sinh viên."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		Instant startAt = Instant.now().plus(Duration.ofDays(5));
		Instant endAt = startAt.plus(Duration.ofHours(3));
		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/events", """
			{
				"name": "Đêm nhạc mùa thu %s",
				"description": "Chương trình âm nhạc mở cho khách",
				"startAt": "%s",
				"endAt": "%s",
				"format": "OFFLINE",
				"location": "Hội trường lớn",
				"capacity": 2,
				"openToGuests": true,
				"asDraft": false
			}
			""".formatted(marker, startAt, endAt));
		assertThat(created.statusCode()).isEqualTo(201);
		JsonNode eventJson = json(created);
		String eventId = eventJson.path("id").asString();
		assertThat(eventJson.path("status").asString()).isEqualTo("APPROVED");

		HttpResponse<String> opened = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/transitions", """
			{"action": "OPEN_REGISTRATION", "version": %d}
			""".formatted(eventJson.path("version").asLong()));
		assertThat(opened.statusCode()).isEqualTo(200);
		assertThat(json(opened).path("status").asString()).isEqualTo("REGISTRATION_OPEN");

		HttpResponse<String> sub = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/subcommittees", """
			{"name": "Tiểu ban Truyền thông", "description": "Phụ trách truyền thông", "quota": 5}
			""");
		assertThat(sub.statusCode()).isEqualTo(201);
		String subId = json(sub).path("id").asString();

		HttpResponse<String> signupOpen = founder.send("PUT", "/clubs/" + clubId + "/events/" + eventId + "/staff-signup", """
			{"open": true, "version": %d}
			""".formatted(json(opened).path("version").asLong()));
		assertThat(signupOpen.statusCode()).isEqualTo(200);

		HttpResponse<String> signedUp = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/staff-signups", """
			{"subcommitteeId": "%s", "note": ""}
			""".formatted(subId));
		assertThat(signedUp.statusCode()).isEqualTo(201);
		assertThat(json(signedUp).path("mySubcommitteeName").asString()).isEqualTo("Tiểu ban Truyền thông");

		HttpResponse<String> memberReg = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/registrations", null);
		assertThat(memberReg.statusCode()).isEqualTo(201);
		assertThat(json(memberReg).path("status").asString()).isEqualTo("CONFIRMED");

		Session guest = new Session();
		HttpResponse<String> pub = guest.send("GET", "/public/events/" + eventId, null);
		assertThat(pub.statusCode()).isEqualTo(200);
		assertThat(json(pub).path("registrationOpen").asBoolean()).isTrue();

		guest.send("GET", "/me", null);
		HttpResponse<String> guestReg = guest.send("POST", "/public/events/" + eventId + "/guest-registrations", """
			{"fullName": "Lê Khách Mời", "email": "guest-%s@example.com", "phone": "0912345678"}
			""".formatted(marker));
		assertThat(guestReg.statusCode()).isEqualTo(201);
		String code = json(guestReg).path("code").asString();
		assertThat(json(guestReg).path("status").asString()).isEqualTo("CONFIRMED");

		HttpResponse<String> pass = guest.send("GET", "/public/guest-passes/" + code, null);
		assertThat(pass.statusCode()).isEqualTo(200);
		assertThat(json(pass).path("emailHint").asString()).contains("***");

		HttpResponse<String> cancelledPass = guest.send("POST", "/public/guest-passes/" + code + "/cancellation", null);
		assertThat(cancelledPass.statusCode()).isEqualTo(200);
		assertThat(json(cancelledPass).path("status").asString()).isEqualTo("CANCELLED");

		HttpResponse<String> sub2 = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/subcommittees", """
			{"name": "Tiểu ban Hậu cần", "description": "Chuẩn bị thiết bị", "quota": 5}
			""");
		assertThat(sub2.statusCode()).isEqualTo(201);
		String sub2Id = json(sub2).path("id").asString();

		HttpResponse<String> secondJoin = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/staff-signups", """
			{"subcommitteeId": "%s", "note": ""}
			""".formatted(sub2Id));
		assertThat(secondJoin.statusCode()).isEqualTo(201);

		String ctvEmail = "ctv-" + marker + "@example.com";
		Session ctv = signUp(ctvEmail);
		HttpResponse<String> addedCtv = founder.send(
			"POST", "/clubs/" + clubId + "/events/" + eventId + "/subcommittees/" + sub2Id + "/collaborators", """
			{"email": "%s"}
			""".formatted(ctvEmail));
		assertThat(addedCtv.statusCode()).isEqualTo(200);

		HttpResponse<String> ctvViewEvent = ctv.send("GET", "/clubs/" + clubId + "/events/" + eventId, null);
		assertThat(ctvViewEvent.statusCode()).isEqualTo(200);
		HttpResponse<String> ctvCalendar = ctv.send(
			"GET", "/me/calendar?from=" + java.time.LocalDate.now().toString()
				+ "&to=" + java.time.LocalDate.now().plusDays(14).toString(), null);
		assertThat(ctvCalendar.statusCode()).isEqualTo(200);
		assertThat(json(ctvCalendar).path("items").toString()).contains(eventId);

		HttpResponse<String> detailBeforeCancel = founder.send("GET", "/clubs/" + clubId + "/events/" + eventId, null);
		long versionBeforeCancel = json(detailBeforeCancel).path("version").asLong();
		HttpResponse<String> cancelledEvent = founder.send("POST", "/clubs/" + clubId + "/events/" + eventId + "/transitions", """
			{"action": "CANCEL", "version": %d, "reason": "Hủy sự kiện do thời tiết xấu"}
			""".formatted(versionBeforeCancel));
		assertThat(cancelledEvent.statusCode()).isEqualTo(200);
		HttpResponse<String> regsAfterCancel = founder.send("GET", "/clubs/" + clubId + "/events/" + eventId + "/registrations", null);
		assertThat(regsAfterCancel.statusCode()).isEqualTo(200);
		assertThat(json(regsAfterCancel).path("totalElements").asInt()).isGreaterThanOrEqualTo(1);
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		HttpResponse<String> register = session.send("POST", "/auth/register", """
			{"fullName": "Nguyễn Sự Kiện", "email": "%s", "password": "Password123"}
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

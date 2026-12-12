package com.clubee.server.modules.asset;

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
class AssetFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void createLoanReturnAndRecordIncidentFlow() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session founder = signUp("asset-founder-" + marker + "@example.com");
		Session outsider = signUp("asset-outsider-" + marker + "@example.com");

		HttpResponse<String> clubRes = founder.send("POST", "/clubs", """
			{"name": "CLB Nhạc cụ %s", "shortName": "NC", "field": "Âm nhạc", "description": "CLB âm nhạc sinh viên."}
			""".formatted(marker));
		assertThat(clubRes.statusCode()).isEqualTo(201);
		String clubId = json(clubRes).path("id").asString();

		assertThat(outsider.send("GET", "/clubs/" + clubId + "/assets", null).statusCode()).isEqualTo(403);

		HttpResponse<String> created = founder.send("POST", "/clubs/" + clubId + "/assets", """
			{
				"name": "Đàn Guitar %s",
				"category": "INSTRUMENT",
				"unitValue": 1200000,
				"location": "Phòng CLB A101",
				"custodianId": null,
				"note": "Đàn mới",
				"quantities": {"good": 3, "damaged": 0, "lost": 0, "disposed": 0}
			}
			""".formatted(marker));
		assertThat(created.statusCode()).isEqualTo(201);
		String assetId = json(created).path("id").asString();
		assertThat(json(created).path("available").asInt()).isEqualTo(3);

		LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
		HttpResponse<String> loanRes = founder.send("POST", "/clubs/" + clubId + "/assets/" + assetId + "/loans", """
			{
				"quantity": 2,
				"purpose": "Tập luyện cho đêm nhạc mùa thu",
				"borrowOn": "%s",
				"dueOn": "%s"
			}
			""".formatted(today, today.plusDays(5)));
		assertThat(loanRes.statusCode()).isEqualTo(201);
		JsonNode loan = json(loanRes);
		String loanId = loan.path("id").asString();
		long loanVersion = loan.path("version").asLong();

		HttpResponse<String> approved = founder.send("POST", "/clubs/" + clubId + "/asset-loans/" + loanId + "/approval", """
			{"version": %d}
			""".formatted(loanVersion));
		assertThat(approved.statusCode()).isEqualTo(200);
		assertThat(json(approved).path("status").asString()).isEqualTo("ON_LOAN");

		JsonNode duringLoan = json(founder.send("GET", "/clubs/" + clubId + "/assets/" + assetId, null));
		assertThat(duringLoan.path("onLoan").asInt()).isEqualTo(2);
		assertThat(duringLoan.path("available").asInt()).isEqualTo(1);

		long approvedVersion = json(approved).path("version").asLong();
		HttpResponse<String> returned = founder.send("POST", "/clubs/" + clubId + "/asset-loans/" + loanId + "/return", """
			{
				"good": 1,
				"damaged": 1,
				"lost": 0,
				"note": "Bị đứt dây và trầy thùng đàn",
				"incident": {"resolution": "REPAIR", "resolutionNote": "Mang đi sửa tại tiệm", "photoIds": []},
				"version": %d
			}
			""".formatted(approvedVersion));
		assertThat(returned.statusCode()).isEqualTo(200);
		assertThat(json(returned).path("status").asString()).isEqualTo("RETURNED");

		JsonNode afterReturn = json(founder.send("GET", "/clubs/" + clubId + "/assets/" + assetId, null));
		assertThat(afterReturn.path("quantities").path("good").asInt()).isEqualTo(2);
		assertThat(afterReturn.path("quantities").path("damaged").asInt()).isEqualTo(1);
		assertThat(afterReturn.path("onLoan").asInt()).isEqualTo(0);

		JsonNode incidents = json(founder.send("GET", "/clubs/" + clubId + "/asset-incidents?assetId=" + assetId, null));
		assertThat(incidents.path("totalElements").asInt()).isEqualTo(1);
		assertThat(incidents.path("content").get(0).path("kind").asString()).isEqualTo("DAMAGED");
	}

	private Session signUp(String email) throws Exception {
		Session session = new Session();
		session.send("GET", "/me", null);
		HttpResponse<String> register = session.send("POST", "/auth/register", """
			{"fullName": "Nguyễn Văn A", "email": "%s", "password": "Password123"}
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

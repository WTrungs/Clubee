package com.clubee.server.modules.account;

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
import java.util.Optional;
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
class AccountFlowIT {

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	private final CookieManager cookies = new CookieManager();

	private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

	@Test
	void registerLoginMeLogout() throws Exception {
		HttpResponse<String> anonymous = send("GET", "/me", null);
		assertThat(anonymous.statusCode()).isEqualTo(401);
		assertThat(json(anonymous).path("code").asString()).isEqualTo("UNAUTHENTICATED");
		assertThat(cookie("XSRF-TOKEN")).isPresent();

		HttpResponse<String> registered = send("POST", "/auth/register", """
			{"fullName": "Nguyễn An", "email": "An@Example.com", "password": "matkhau123"}
			""");
		assertThat(registered.statusCode()).isEqualTo(201);
		assertThat(json(registered).path("email").asString()).isEqualTo("an@example.com");

		HttpResponse<String> pending = send("POST", "/auth/login", """
			{"email": "an@example.com", "password": "matkhau123"}
			""");
		assertThat(pending.statusCode()).isEqualTo(403);
		assertThat(json(pending).path("code").asString()).isEqualTo("EMAIL_NOT_VERIFIED");

		Account account = accountRepository.findByEmailIgnoreCase("an@example.com").orElseThrow();
		account.activate();
		accountRepository.saveAndFlush(account);

		String tokenBeforeLogin = cookie("XSRF-TOKEN").orElseThrow().getValue();

		HttpResponse<String> login = send("POST", "/auth/login", """
			{"email": "AN@example.com", "password": "matkhau123"}
			""");
		assertThat(login.statusCode()).isEqualTo(200);
		assertThat(cookie("XSRF-TOKEN")).hasValueSatisfying(
			token -> assertThat(token.getValue()).isNotBlank().isNotEqualTo(tokenBeforeLogin));

		assertThat(json(login).path("id").asString()).isEqualTo(account.getId().toString());
		assertThat(cookie("SESSION")).hasValueSatisfying(session -> assertThat(session.isHttpOnly()).isTrue());

		HttpResponse<String> staleToken = send("POST", "/auth/logout", null, tokenBeforeLogin);
		assertThat(staleToken.statusCode()).isEqualTo(403);
		assertThat(json(staleToken).path("code").asString()).isEqualTo("CSRF");

		Integer maxInactiveSeconds = jdbcTemplate.queryForObject(
			"SELECT max_inactive_interval FROM spring_session WHERE principal_name = ?", Integer.class,
			account.getId().toString());
		assertThat(maxInactiveSeconds).isEqualTo(7 * 24 * 60 * 60);

		HttpResponse<String> me = send("GET", "/me", null);
		assertThat(me.statusCode()).isEqualTo(200);
		assertThat(json(me).path("email").asString()).isEqualTo("an@example.com");
		assertThat(json(me).path("memberships").isEmpty()).isTrue();

		String tokenBeforeLogout = cookie("XSRF-TOKEN").orElseThrow().getValue();
		assertThat(send("POST", "/auth/logout", null).statusCode()).isEqualTo(204);
		assertThat(cookie("XSRF-TOKEN")).hasValueSatisfying(
			token -> assertThat(token.getValue()).isNotBlank().isNotEqualTo(tokenBeforeLogout));

		HttpResponse<String> loginAgain = send("POST", "/auth/login", """
			{"email": "an@example.com", "password": "matkhau123"}
			""");
		assertThat(loginAgain.statusCode()).isEqualTo(200);
		assertThat(send("POST", "/auth/logout", null).statusCode()).isEqualTo(204);

		HttpResponse<String> afterLogout = send("GET", "/me", null);
		assertThat(afterLogout.statusCode()).isEqualTo(401);
	}

	private HttpResponse<String> send(String method, String path, String body) throws Exception {
		return send(method, path, body, cookie("XSRF-TOKEN").map(HttpCookie::getValue).orElse(null));
	}

	private HttpResponse<String> send(String method, String path, String body, String csrfToken) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
			.header("Content-Type", "application/json")
			.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
		if (csrfToken != null) {
			request.header("X-XSRF-TOKEN", csrfToken);
		}
		return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
	}

	private Optional<HttpCookie> cookie(String name) {
		return cookies.getCookieStore().getCookies().stream()
			.filter(cookie -> cookie.getName().equals(name))
			.findFirst();
	}

	private JsonNode json(HttpResponse<String> response) {
		return jsonMapper.readTree(response.body());
	}

}

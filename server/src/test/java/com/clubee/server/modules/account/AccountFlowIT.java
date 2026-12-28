package com.clubee.server.modules.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.account.dto.NotificationCategory;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.account.service.PasswordService;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.Arrays;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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
	private PasswordService passwordService;

	@Autowired
	private JsonMapper jsonMapper;

	private final CookieManager cookies = new CookieManager();

	private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

	@Test
	void administratorManagesAccountsAndLockedSessionStopsWorking() throws Exception {
		send("GET", "/me", null);
		assertThat(send("POST", "/auth/register", """
			{"fullName":"Quản trị","email":"acc-admin@example.com","password":"matkhau123", "studentId": "23529001", "facultyId": "f-se", "className": "KTPM2023.1"}
			""").statusCode()).isEqualTo(201);
		assertThat(send("POST", "/auth/email-verifications/" + mailedToken("acc-admin@example.com", "verify-email")
			+ "/completion", null).statusCode()).isEqualTo(204);
		Account administrator = accountRepository.findByEmailIgnoreCase("acc-admin@example.com").orElseThrow();
		administrator.grantAdmin();
		accountRepository.saveAndFlush(administrator);
		assertThat(send("POST", "/auth/login", """
			{"email":"acc-admin@example.com","password":"matkhau123"}
			""").statusCode()).isEqualTo(200);

		AccountFlowIT member = new AccountFlowIT();
		member.port = port;
		member.jsonMapper = jsonMapper;
		member.send("GET", "/me", null);
		assertThat(member.send("POST", "/auth/register", """
			{"fullName":"Trần Quân","email":"acc-target@example.com","password":"matkhau123", "studentId": "23529002", "facultyId": "f-se", "className": "KTPM2023.1"}
			""").statusCode()).isEqualTo(201);
		assertThat(member.send("POST", "/auth/email-verifications/" + mailedToken("acc-target@example.com", "verify-email")
			+ "/completion", null).statusCode()).isEqualTo(204);
		assertThat(member.send("POST", "/auth/login", """
			{"email":"acc-target@example.com","password":"matkhau123"}
			""").statusCode()).isEqualTo(200);
		assertThat(member.send("GET", "/admin/accounts", null).statusCode()).isEqualTo(403);
		var list = json(send("GET", "/admin/accounts?q=acc-target", null));
		assertThat(list.path("totalElements").asInt()).isEqualTo(1);
		var item = list.path("content").get(0);
		String id = item.path("id").asString();
		long version = item.path("version").asLong();
		var detail = json(send("GET", "/admin/accounts/" + id, null));
		assertThat(detail.path("id").asString()).isEqualTo(id);
		assertThat(detail.path("email").asString()).isEqualTo("acc-target@example.com");
		assertThat(detail.has("memberships")).isFalse();
		assertThat(detail.path("studentInfo").path("studentId").asString())
			.isEqualTo("23529002");
		String lock = "{\"action\":\"LOCK\",\"reason\":\"Vi phạm nội quy\",\"version\":" + version + "}";
		var locked = send("POST", "/admin/accounts/" + id + "/transitions", lock);
		assertThat(locked.statusCode()).isEqualTo(200);
		assertThat(json(locked).path("status").asString()).isEqualTo("LOCKED");
		assertThat(send("POST", "/admin/accounts/" + id + "/transitions", lock).statusCode()).isEqualTo(409);
		long nextVersion = json(locked).path("version").asLong();
		var unlocked = send("POST", "/admin/accounts/" + id + "/transitions",
			"{\"action\":\"UNLOCK\",\"reason\":\"Đã xác minh\",\"version\":" + nextVersion + "}");
		assertThat(unlocked.statusCode()).isEqualTo(200);
		assertThat(member.send("GET", "/me", null).statusCode()).isEqualTo(401);
		assertThat(send("POST", "/admin/accounts/" + id + "/password-reset-links", null).statusCode()).isEqualTo(202);
		assertThat(json(send("GET", "/admin/accounts/" + id, null)).path("lockHistory").size()).isEqualTo(2);
		assertThat(json(send("GET", "/admin/metrics", null)).path("systemErrorsLast24h").isNull()).isTrue();
		jdbcTemplate.update("UPDATE system_error_observation_start SET started_at = CURRENT_TIMESTAMP - INTERVAL '25 hours' WHERE id = 1");
		try {
			org.slf4j.LoggerFactory.getLogger(AccountFlowIT.class).error("Synthetic system error for metric verification");
			assertThat(json(send("GET", "/admin/metrics", null)).path("systemErrorsLast24h").asLong()).isGreaterThanOrEqualTo(1);
		}
		finally {
			jdbcTemplate.update("UPDATE system_error_observation_start SET started_at = CURRENT_TIMESTAMP WHERE id = 1");
		}
	}

	@Test
	void notificationPreferencesPersistAndRejectStaleWrites() throws Exception {
		assertThat(send("GET", "/me/notification-preferences", null).statusCode()).isEqualTo(401);
		assertThat(send("POST", "/auth/register", """
			{"fullName":"Nguyễn Tâm","email":"notification-flow@example.com","password":"matkhau123", "studentId": "23529003", "facultyId": "f-se", "className": "KTPM2023.1"}
			""").statusCode()).isEqualTo(201);
		assertThat(send("POST", "/auth/email-verifications/" + mailedToken("notification-flow@example.com", "verify-email")
			+ "/completion", null).statusCode()).isEqualTo(204);
		assertThat(send("POST", "/auth/login", """
			{"email":"notification-flow@example.com","password":"matkhau123"}
			""").statusCode()).isEqualTo(200);
		var initial = json(send("GET", "/me/notification-preferences", null));
		assertThat(initial.path("version").asInt()).isZero();
		assertThat(initial.path("categories").size()).isEqualTo(10);
		String categories = Arrays.stream(NotificationCategory.values())
			.map(category -> "{\"category\":\"" + category + "\",\"email\":"
				+ (category != NotificationCategory.TASK) + ",\"push\":true}")
			.collect(Collectors.joining(",", "[", "]"));
		String body = "{\"categories\":" + categories + ",\"version\":0}";
		assertThat(send("PUT", "/me/notification-preferences", body, null).statusCode()).isEqualTo(403);
		var updated = send("PUT", "/me/notification-preferences", body);
		assertThat(updated.statusCode()).isEqualTo(200);
		assertThat(json(updated).path("version").asInt()).isEqualTo(1);
		assertThat(send("PUT", "/me/notification-preferences", body).statusCode()).isEqualTo(409);
		var persisted = json(send("GET", "/me/notification-preferences", null));
		assertThat(persisted.path("version").asInt()).isEqualTo(1);
		assertThat(persisted.path("categories").get(1).path("email").asBoolean()).isFalse();
	}

	@Test
	void registerLoginMeLogout() throws Exception {
		HttpResponse<String> anonymous = send("GET", "/me", null);
		assertThat(anonymous.statusCode()).isEqualTo(401);
		assertThat(json(anonymous).path("code").asString()).isEqualTo("UNAUTHENTICATED");
		assertThat(cookie("XSRF-TOKEN")).isPresent();

		HttpResponse<String> registered = send("POST", "/auth/register", """
			{"fullName": "Nguyễn An", "email": "An@Example.com", "password": "matkhau123", "studentId": "23529004", "facultyId": "f-se", "className": "KTPM2023.1"}
			""");
		assertThat(registered.statusCode()).isEqualTo(201);
		assertThat(json(registered).path("email").asString()).isEqualTo("an@example.com");

		HttpResponse<String> pending = send("POST", "/auth/login", """
			{"email": "an@example.com", "password": "matkhau123"}
			""");
		assertThat(pending.statusCode()).isEqualTo(403);
		assertThat(json(pending).path("code").asString()).isEqualTo("EMAIL_NOT_VERIFIED");

		String verification = "/auth/email-verifications/" + mailedToken("an@example.com", "verify-email") + "/completion";
		assertThat(send("POST", verification, null).statusCode()).isEqualTo(204);
		HttpResponse<String> reused = send("POST", verification, null);
		assertThat(reused.statusCode()).isEqualTo(422);
		assertThat(json(reused).path("code").asString()).isEqualTo("VERIFICATION_LINK_USED");

		Account account = accountRepository.findByEmailIgnoreCase("an@example.com").orElseThrow();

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

	@Test
	void changingOrResettingPasswordRevokesSessions() throws Exception {
		send("GET", "/me", null);
		send("POST", "/auth/register", """
			{"fullName": "Trần Bình", "email": "binh@example.com", "password": "matkhau123", "studentId": "23529005", "facultyId": "f-se", "className": "KTPM2023.1"}
			""");
		send("POST", "/auth/email-verifications/" + mailedToken("binh@example.com", "verify-email") + "/completion", null);
		String login = """
			{"email": "binh@example.com", "password": "%s"}
			""";
		assertThat(send("POST", "/auth/login", login.formatted("matkhau123")).statusCode()).isEqualTo(200);

		AccountFlowIT otherDevice = new AccountFlowIT();
		otherDevice.port = port;
		otherDevice.jsonMapper = jsonMapper;
		otherDevice.send("GET", "/me", null);
		assertThat(otherDevice.send("POST", "/auth/login", login.formatted("matkhau123")).statusCode()).isEqualTo(200);

		assertThat(send("POST", "/me/password", """
			{"currentPassword": "matkhau123", "newPassword": "matkhau456"}
			""").statusCode()).isEqualTo(204);
		assertThat(send("GET", "/me", null).statusCode()).isEqualTo(200);
		assertThat(otherDevice.send("GET", "/me", null).statusCode()).isEqualTo(401);

		assertThat(send("POST", "/auth/password-reset-requests", """
			{"email": "BINH@example.com"}
			""").statusCode()).isEqualTo(202);
		String reset = "/auth/password-resets/" + mailedToken("binh@example.com", "reset-password");
		HttpResponse<String> link = send("GET", reset, null);
		assertThat(json(link).path("status").asString()).isEqualTo("VALID");
		assertThat(json(link).path("emailHint").asString()).isEqualTo("bi***@example.com");

		send("POST", "/auth/logout", null);
		assertThat(send("POST", reset + "/completion", """
			{"newPassword": "matkhau789"}
			""").statusCode()).isEqualTo(204);
		assertThat(send("GET", "/me", null).statusCode()).isEqualTo(401);
		assertThat(json(send("GET", reset, null)).path("status").asString()).isEqualTo("USED");
		assertThat(send("POST", "/auth/login", login.formatted("matkhau456")).statusCode()).isEqualTo(401);
		assertThat(send("POST", "/auth/login", login.formatted("matkhau789")).statusCode()).isEqualTo(200);
	}

	@Test
	void databaseErrorsDoNotRevealPersonalData() {
		String insert = """
			insert into account (id, email, full_name, password_hash, status, account_type, student_id, faculty_id,
				class_name, created_at, updated_at, version)
			values (gen_random_uuid(), ?, 'Người Thử', 'x', 'ACTIVE', 'USER', 'LOG00001', 'f-se', 'KTPM2023.1', now(), now(), 0)
			""";
		jdbcTemplate.update(insert, "log-one@example.com");

		assertThatThrownBy(() -> jdbcTemplate.update(insert, "log-two@example.com"))
			.isInstanceOf(DataIntegrityViolationException.class)
			.rootCause()
			.message()
			.contains("account_student_id_ux")
			.doesNotContainIgnoringCase("LOG00001");
	}

	@Test
	void schoolCatalogIsPublic() throws Exception {
		JsonNode faculties = json(send("GET", "/school/faculties", null));
		assertThat(faculties.size()).isEqualTo(6);
		assertThat(faculties.get(0).path("id").asString()).isEqualTo("f-se");
		assertThat(faculties.get(0).path("classes").size()).isEqualTo(8);
		JsonNode locations = json(send("GET", "/school/locations", null));
		assertThat(locations.size()).isEqualTo(13);
		assertThat(locations.get(0).path("area").asString()).isEqualTo("Hội trường");
	}

	@Test
	void profileAndEmailChange() throws Exception {
		send("GET", "/me", null);
		send("POST", "/auth/register", """
			{"fullName": "Lê Chi", "email": "chi@example.com", "password": "matkhau123", "studentId": "23529006", "facultyId": "f-se", "className": "KTPM2023.1"}
			""");
		send("POST", "/auth/email-verifications/" + mailedToken("chi@example.com", "verify-email") + "/completion", null);
		String login = """
			{"email": "%s", "password": "matkhau123"}
			""";
		send("POST", "/auth/login", login.formatted("chi@example.com"));
		long version = json(send("GET", "/me/profile", null)).path("version").asLong();
		send("POST", "/auth/login", login.formatted("chi@example.com"));

		HttpResponse<String> updated = send("PATCH", "/me/profile", """
			{"fullName": "Lê Mai Chi", "phone": "0912 345 678", "birthDate": "2004-05-20", "studentId": "2352abcd",
				"facultyId": "f-cs", "className": "KHMT2024.2", "version": %d}
			""".formatted(version));
		assertThat(updated.statusCode()).isEqualTo(200);
		assertThat(json(updated).path("phone").asString()).isEqualTo("0912345678");
		assertThat(json(updated).path("birthDate").asString()).isEqualTo("2004-05-20");
		assertThat(json(updated).has("pendingEmail")).isTrue();
		assertThat(json(updated).path("studentInfo").path("facultyName").asString()).isEqualTo("Khoa học máy tính");
		assertThat(json(send("GET", "/me", null)).path("studentInfo").path("className").asString())
			.isEqualTo("KHMT2024.2");

		HttpResponse<String> taken = send("POST", "/auth/register", """
			{"fullName": "Lê Trùng", "email": "chi-trung@example.com", "password": "matkhau123", "studentId": "2352ABCD",
				"facultyId": "f-cs", "className": "KHMT2024.2"}
			""");
		assertThat(taken.statusCode()).isEqualTo(409);
		assertThat(json(taken).path("code").asString()).isEqualTo("STUDENT_ID_TAKEN");

		HttpResponse<String> stale = send("PATCH", "/me/profile", """
			{"fullName": "Lê Chi", "phone": null, "birthDate": null, "studentId": "2352abcd",
				"facultyId": "f-cs", "className": "KHMT2024.2", "version": %d}
			""".formatted(version));
		assertThat(stale.statusCode()).isEqualTo(409);
		assertThat(json(stale).path("code").asString()).isEqualTo("VERSION_CONFLICT");

		assertThat(send("POST", "/me/email-change-requests", """
			{"newEmail": "Chi.Moi@example.com", "currentPassword": "matkhau123"}
			""").statusCode()).isEqualTo(202);
		assertThat(json(send("GET", "/me/profile", null)).path("pendingEmail").asString()).isEqualTo("chi.moi@example.com");

		String token = mailedToken("chi.moi@example.com", "verify-email");
		assertThat(send("POST", "/auth/email-verifications/" + token + "/completion", null).statusCode()).isEqualTo(204);
		assertThat(json(send("GET", "/me/profile", null)).path("email").asString()).isEqualTo("chi.moi@example.com");
		assertThat(send("POST", "/auth/login", login.formatted("chi.moi@example.com")).statusCode()).isEqualTo(200);
	}

	@Test
	void simultaneousResetRequestsSendOneMail() throws Exception {
		send("GET", "/me", null);
		send("POST", "/auth/register", """
			{"fullName": "Phạm Dũng", "email": "dung@example.com", "password": "matkhau123", "studentId": "23529007", "facultyId": "f-se", "className": "KTPM2023.1"}
			""");
		send("POST", "/auth/email-verifications/" + mailedToken("dung@example.com", "verify-email") + "/completion", null);
		CountDownLatch start = new CountDownLatch(1);
		try (ExecutorService executor = Executors.newFixedThreadPool(5)) {
			List<Future<?>> requests = IntStream.range(0, 5)
				.<Future<?>>mapToObj(index -> executor.submit(() -> {
					start.await();
					passwordService.requestReset("dung@example.com");
					return null;
				}))
				.toList();
			start.countDown();
			for (Future<?> request : requests) {
				request.get(30, TimeUnit.SECONDS);
			}
		}

		assertThat(jdbcTemplate.queryForObject(
			"SELECT count(*) FROM mail_outbox WHERE recipient = ? AND body LIKE ?",
			Integer.class, "dung@example.com", "%/reset-password?token=%")).isEqualTo(1);
	}

	@Test
	void expiredVerificationLinkCanBeReplaced() throws Exception {
		send("GET", "/me", null);
		send("POST", "/auth/register", """
			{"fullName": "Đỗ Giang", "email": "giang@example.com", "password": "matkhau123", "studentId": "23529008", "facultyId": "f-se", "className": "KTPM2023.1"}
			""");
		String first = mailedToken("giang@example.com", "verify-email");
		String resend = """
			{"email": "GIANG@example.com"}
			""";

		assertThat(send("POST", "/auth/email-verification-requests", resend).statusCode()).isEqualTo(202);
		assertThat(mailCount("giang@example.com")).isEqualTo(1);

		jdbcTemplate.update("""
			UPDATE account_token SET created_at = created_at - INTERVAL '2 days', expires_at = expires_at - INTERVAL '2 days'
			WHERE account_id = (SELECT id FROM account WHERE email = ?)
			""", "giang@example.com");
		HttpResponse<String> expired = send("POST", "/auth/email-verifications/" + first + "/completion", null);
		assertThat(expired.statusCode()).isEqualTo(422);
		assertThat(json(expired).path("code").asString()).isEqualTo("VERIFICATION_LINK_EXPIRED");

		assertThat(send("POST", "/auth/email-verification-requests", resend).statusCode()).isEqualTo(202);
		assertThat(mailCount("giang@example.com")).isEqualTo(2);
		assertThat(json(send("POST", "/auth/email-verifications/" + first + "/completion", null)).path("code").asString())
			.isEqualTo("VERIFICATION_LINK_USED");
		String second = mailedToken("giang@example.com", "verify-email");
		assertThat(send("POST", "/auth/email-verifications/" + second + "/completion", null).statusCode()).isEqualTo(204);
	}

	@Test
	void lockingAnAccountEndsItsSession() throws Exception {
		send("GET", "/me", null);
		send("POST", "/auth/register", """
			{"fullName": "Vũ Khoa", "email": "khoa@example.com", "password": "matkhau123", "studentId": "23529009", "facultyId": "f-se", "className": "KTPM2023.1"}
			""");
		send("POST", "/auth/email-verifications/" + mailedToken("khoa@example.com", "verify-email") + "/completion", null);
		send("POST", "/auth/login", """
			{"email": "khoa@example.com", "password": "matkhau123"}
			""");
		assertThat(send("GET", "/clubs", null).statusCode()).isEqualTo(200);

		jdbcTemplate.update("UPDATE account SET status = 'LOCKED' WHERE email = ?", "khoa@example.com");

		assertThat(send("GET", "/clubs", null).statusCode()).isEqualTo(401);
		jdbcTemplate.update("UPDATE account SET status = 'ACTIVE' WHERE email = ?", "khoa@example.com");
		assertThat(send("GET", "/clubs", null).statusCode()).isEqualTo(401);
	}

	private int mailCount(String recipient) {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM mail_outbox WHERE recipient = ?", Integer.class, recipient);
	}

	private String mailedToken(String recipient, String page) {
		String body = jdbcTemplate.queryForObject(
			"SELECT body FROM mail_outbox WHERE recipient = ? AND body LIKE ? ORDER BY created_at DESC LIMIT 1",
			String.class, recipient, "%/" + page + "?token=%");
		Matcher matcher = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(body);
		assertThat(matcher.find()).isTrue();
		return matcher.group(1);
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

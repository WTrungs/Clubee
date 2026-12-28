package com.clubee.server.modules.roster;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.api.MainDepartment;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipExit;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipSeed;
import com.clubee.server.modules.term.api.TermApi;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
abstract class RosterFlow {

	static final LocalDate TODAY = LocalDate.now(ClockConfig.ZONE);

	@LocalServerPort
	private int port;

	@Autowired
	AccountRepository accounts;

	@Autowired
	MembershipProvisioning memberships;

	@Autowired
	TermApi terms;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	JsonMapper json;

	Club newClub() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("roster-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		String id = expect(201, president.send("POST", "/clubs", """
			{"name": "CLB Thử %s", "shortName": "CT", "field": "Học thuật", "description": "Câu lạc bộ thử quản lý thành viên."}
			""".formatted(marker))).path("id").asString();
		jdbc.update("update club set founded_on = ? where id = ?", TODAY.minusDays(400), UUID.fromString(id));
		return new Club(id, marker, president);
	}

	Department department(Club club, String name) throws Exception {
		JsonNode created = expect(201, club.president.send("POST", club.path("/departments"),
			"{\"name\": \"%s\", \"description\": \"\"}".formatted(name)));
		return new Department(created.path("id").asString(), name);
	}

	Session person(Club club, String key, String fullName) throws Exception {
		return signUp("roster-" + key + "-" + club.marker + "@example.com", fullName);
	}

	Session member(Club club, String key, String fullName, Department department, MemberStatus status)
		throws Exception {
		Session session = person(club, key, fullName);
		enroll(club, session, department, status, 60);
		return session;
	}

	void enroll(Club club, Session session, Department department, MemberStatus status, int joinedDaysAgo) {
		memberships.createIfMissing(new MembershipSeed(club.uuid(), accountId(session), status,
			TODAY.minusDays(joinedDaysAgo), null, main(department), null, null, null, null, null, null, null,
			accountId(club.president)));
	}

	void enrollFormer(Club club, Session session, Department department, int joinedDaysAgo, int leftDaysAgo,
		MembershipExit exitKind, String reason) {
		memberships.createIfMissing(new MembershipSeed(club.uuid(), accountId(session), MemberStatus.LEFT,
			TODAY.minusDays(joinedDaysAgo), TODAY.minusDays(leftDaysAgo), main(department), null, null, null, null, null,
			exitKind, reason, accountId(club.president)));
	}

	JsonNode assign(Club club, String role, Session holder, String scopeId) throws Exception {
		return assign(club, role, null, holder, scopeId, TODAY);
	}

	JsonNode assign(Club club, String role, String roleId, Session holder, String scopeId, LocalDate startOn)
		throws Exception {
		return expect(201, club.president.send("POST", club.path("/positions"), """
			{"userId": "%s", "role": "%s", "roleId": %s, "scopeId": "%s", "startOn": "%s", "endOn": "%s"}
			""".formatted(accountId(holder), role, roleId == null ? "null" : "\"" + roleId + "\"", scopeId, startOn,
			terms.findCurrent(club.uuid()).orElseThrow().endOn())));
	}

	String membershipOf(Club club, Session session) {
		return jdbc.queryForObject("""
			select id from membership where club_id = ? and account_id = ? order by requested_at desc limit 1
			""", UUID.class, club.uuid(), accountId(session)).toString();
	}

	void collectStudentIds(Club club) {
		jdbc.update("update club set collects_student_id = true where id = ?", club.uuid());
	}

	UUID accountId(Session session) {
		return accounts.findByEmailIgnoreCase(session.email).orElseThrow().getId();
	}

	JsonNode expect(int status, HttpResponse<String> response) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		return json.readTree(response.body());
	}

	String code(int status, HttpResponse<String> response) {
		return expect(status, response).path("code").asString();
	}

	static List<String> texts(JsonNode values) {
		List<String> texts = new ArrayList<>();
		values.forEach(value -> texts.add(value.asString()));
		return texts;
	}

	static List<String> names(JsonNode page) {
		List<String> names = new ArrayList<>();
		page.path("content").forEach(row -> names.add(row.path("person").path("fullName").asString()));
		return names;
	}

	Session signUp(String email, String fullName) throws Exception {
		Session session = new Session(email);
		session.send("GET", "/me", null);
		String credentials = """
			{"fullName": "%s", "email": "%s", "password": "matkhau123", %s}
			""".formatted(fullName, email, StudentFixtures.fields(email));
		assertThat(session.send("POST", "/auth/register", credentials).statusCode()).isEqualTo(201);
		Account account = accounts.findByEmailIgnoreCase(email).orElseThrow();
		account.activate();
		accounts.saveAndFlush(account);
		assertThat(session.send("POST", "/auth/login", credentials).statusCode()).isEqualTo(200);
		return session;
	}

	private static MainDepartment main(Department department) {
		return department == null ? null : new MainDepartment(UUID.fromString(department.id()), department.name());
	}

	record Department(String id, String name) {
	}

	record Club(String id, String marker, Session president) {

		UUID uuid() {
			return UUID.fromString(id);
		}

		String path(String suffix) {
			return "/clubs/" + id + suffix;
		}

	}

	final class Session {

		final String email;

		private final CookieManager cookies = new CookieManager();

		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		private Session(String email) {
			this.email = email;
		}

		HttpResponse<String> get(String path) throws Exception {
			return send("GET", path, null);
		}

		HttpResponse<String> send(String method, String path, String body) throws Exception {
			return client.send(request(method, path, body), HttpResponse.BodyHandlers.ofString());
		}

		HttpResponse<byte[]> download(String path) throws Exception {
			return client.send(request("GET", path, null), HttpResponse.BodyHandlers.ofByteArray());
		}

		private HttpRequest request(String method, String path, String body) {
			HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
				.header("Content-Type", "application/json")
				.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
					: HttpRequest.BodyPublishers.ofString(body));
			cookies.getCookieStore().getCookies().stream()
				.filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
				.map(HttpCookie::getValue)
				.findFirst()
				.ifPresent(token -> request.header("X-XSRF-TOKEN", token));
			return request.build();
		}

	}

}

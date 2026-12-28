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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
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

	JsonNode event(Club club, Session lead) throws Exception {
		Instant startAt = Instant.now().plus(Duration.ofDays(6)).truncatedTo(ChronoUnit.SECONDS);
		return expect(201, club.president.send("POST", club.path("/events"), """
			{"name": "Đêm nhạc", "description": "Đêm nhạc của CLB", "startAt": "%s", "endAt": "%s", "format": "OFFLINE",
			"location": "Hội trường lớn", "capacity": 50, "openToGuests": false, "leadUserId": "%s"}
			""".formatted(startAt, startAt.plus(Duration.ofHours(3)), accountId(lead))));
	}

	String subcommittee(Club club, String eventId, String name) throws Exception {
		return expect(201, club.president.send("POST", club.path("/events/" + eventId + "/subcommittees"),
			"{\"name\": \"%s\", \"description\": \"\", \"quota\": 5}".formatted(name))).path("id").asString();
	}

	void addStaff(Club club, String eventId, String subcommitteeId, Session member) throws Exception {
		expect(200, club.president.send("POST",
			club.path("/events/" + eventId + "/subcommittees/" + subcommitteeId + "/members"),
			"{\"userId\": \"%s\"}".formatted(accountId(member))));
	}

	HttpResponse<String> createTask(Club club, Session assigner, Session owner, String scopeType, String scopeId,
		String title, Session... collaborators) throws Exception {
		Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
		return assigner.send("POST", club.path("/tasks"), """
			{"scopeType": "%s", "scopeId": %s, "title": "%s", "description": "", "ownerId": "%s", "collaboratorIds": [%s],
			"startAt": "%s", "dueAt": "%s", "prerequisiteIds": [], "priority": "MEDIUM"}
			""".formatted(scopeType, scopeId == null ? "null" : "\"" + scopeId + "\"", title, accountId(owner),
			Arrays.stream(collaborators).map(person -> quoted(accountId(person).toString())).collect(Collectors.joining(", ")), now,
			now.plus(Duration.ofDays(3))));
	}

	JsonNode loan(Club club, Session borrower, String assetName, boolean approved) throws Exception {
		String asset = expect(201, club.president.send("POST", club.path("/assets"), """
			{"name": "%s", "category": "INSTRUMENT", "unitValue": 100000, "location": "Phòng A101", "custodianId": null,
			"note": "", "quantities": {"good": 3, "damaged": 0, "lost": 0, "disposed": 0}}
			""".formatted(assetName))).path("id").asString();
		JsonNode loan = expect(201, borrower.send("POST", club.path("/assets/" + asset + "/loans"), """
			{"quantity": 2, "purpose": "Tập luyện cho đêm nhạc", "borrowOn": "%s", "dueOn": "%s"}
			""".formatted(TODAY, TODAY.plusDays(5))));
		return approved ? expect(200, club.president.send("POST",
			club.path("/asset-loans/" + loan.path("id").asString() + "/approval"),
			"{\"version\": %d}".formatted(loan.path("version").asLong()))) : loan;
	}

	HttpResponse<String> transition(Club club, Session actor, String membershipId, String action, long version,
		String reason, Department department) throws Exception {
		return actor.send("POST", club.path("/members/" + membershipId + "/transitions"), """
			{"action": "%s", "version": %d, "reason": %s, "departmentId": %s}
			""".formatted(action, version, quoted(reason), quoted(department == null ? null : department.id())));
	}

	long versionOf(String membershipId) {
		return jdbc.queryForObject("select version from membership where id = ?", Long.class,
			UUID.fromString(membershipId));
	}

	static String quoted(String value) {
		return value == null ? "null" : "\"" + value + "\"";
	}

	List<Integer> together(Callable<HttpResponse<String>> one, Callable<HttpResponse<String>> two) throws Exception {
		CountDownLatch gate = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> {
				gate.await();
				return one.call().statusCode();
			});
			var second = executor.submit(() -> {
				gate.await();
				return two.call().statusCode();
			});
			gate.countDown();
			return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
		}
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

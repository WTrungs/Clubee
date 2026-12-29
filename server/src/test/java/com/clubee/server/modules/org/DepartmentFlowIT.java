package com.clubee.server.modules.org;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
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
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfig.class, InMemoryObjectStoreConfig.class})
class DepartmentFlowIT {

	@LocalServerPort private int port;
	@Autowired private AccountRepository accounts;
	@Autowired private MembershipRepository memberships;
	@Autowired private TermApi terms;
	@Autowired private JdbcTemplate jdbc;
	@Autowired private JsonMapper json;

	@Test
	void departmentIsManagedFromCreationToClosing() throws Exception {
		var club = club();
		String path = club.departments();
		JsonNode content = expect(201, club.president.send("POST", path, details("  Nội dung ", null)));
		assertThat(content.path("name").asString()).isEqualTo("Nội dung");
		assertThat(content.path("description").asString()).isEmpty();
		assertThat(texts(content.path("allowedActions"))).containsExactly("EDIT", "CLOSE", "ASSIGN_POSITION");
		expect(201, club.president.send("POST", path, details("Hậu cần", null)));

		JsonNode duplicate = expect(400, club.president.send("POST", path, details("NỘI DUNG", null)));
		assertThat(duplicate.path("errors").get(0).path("message").asString())
			.isEqualTo("CLB đã có ban đang hoạt động trùng tên.");
		assertThat(code(403, club.member.send("POST", path, details("Đối ngoại", null)))).isEqualTo("FORBIDDEN");
		assertThat(code(403, club.member.send("PATCH", path + "/" + UUID.randomUUID(), details("Đối ngoại", 0L))))
			.isEqualTo("FORBIDDEN");
		assertThat(code(404, club.president.send("PATCH", path + "/" + UUID.randomUUID(), details("Đối ngoại", 0L))))
			.isEqualTo("DEPARTMENT_NOT_FOUND");
		assertThat(code(403, club.outsider.send("GET", path, null))).isEqualTo("NOT_A_MEMBER");

		String item = path + "/" + content.path("id").asString();
		JsonNode renamed = expect(200, club.president.send("PATCH", item, details("Nội dung số", 0L)));
		assertThat(renamed.path("version").asLong()).isEqualTo(1);
		assertThat(code(409, club.president.send("PATCH", item, details("Tên khác", 0L)))).isEqualTo("VERSION_CONFLICT");
		JsonNode visible = expect(200, club.member.send("GET", path, null));
		assertThat(names(visible)).containsExactly("Hậu cần", "Nội dung số");
		assertThat(visible.get(1).path("allowedActions").size()).isZero();
	}

	@Test
	void departmentClosesOnlyWhenEmptyAndWithoutPositions() throws Exception {
		var club = club();
		String path = club.departments();
		String department = expect(201, club.president.send("POST", path, details("Nội dung", null))).path("id").asString();
		String item = path + "/" + department;
		moveInto(club, club.member, department);
		var head = assign(club, "DEPARTMENT_HEAD", null, club.member, department, LocalDate.now(ClockConfig.ZONE));
		String advisorRole = expect(201, club.president.send("POST", "/clubs/" + club.id + "/roles", """
			{"name": "Cố vấn", "color": "blue", "level": 5, "scopeType": "DEPARTMENT", "permissions": []}
			""")).path("id").asString();
		var advisor = assign(club, "CUSTOM", advisorRole, club.adviser, department,
			LocalDate.now(ClockConfig.ZONE).plusDays(3));

		JsonNode listed = expect(200, club.president.send("GET", path, null)).get(0);
		assertThat(listed.path("memberCount").asInt()).isEqualTo(1);
		assertThat(texts(listed.path("allowedActions")))
			.containsExactly("EDIT", "CLOSE", "ASSIGN_POSITION", "TRANSFER_MEMBERS");
		var leads = new ArrayList<String>();
		listed.path("leads").forEach(lead -> leads.add(lead.path("roleRef").path("name").asString() + " "
			+ lead.path("holder").path("fullName").asString() + " " + lead.path("status").asString()));
		assertThat(leads).containsExactly("Trưởng ban Nguyễn Văn An ACTIVE", "Cố vấn Đỗ Thị Bình UPCOMING");

		JsonNode notEmpty = expect(422, close(club, item, 0));
		assertThat(notEmpty.path("code").asString()).isEqualTo("DEPARTMENT_NOT_EMPTY");
		assertThat(notEmpty.path("detail").asString()).startsWith("Ban Nội dung còn 1 thành viên có ban chính là ban này.");

		revoke(club, head);
		moveInto(club, club.member, null);
		JsonNode hasPositions = expect(422, close(club, item, 0));
		assertThat(hasPositions.path("code").asString()).isEqualTo("DEPARTMENT_HAS_POSITIONS");
		assertThat(hasPositions.path("detail").asString())
			.isEqualTo("Ban Nội dung còn chức vụ chưa kết thúc (Cố vấn Nội dung Đỗ Thị Bình). Thu hồi trước khi đóng ban.");

		revoke(club, advisor);
		assertThat(code(403, club.member.send("POST", item + "/transitions", closing(0)))).isEqualTo("FORBIDDEN");
		JsonNode closed = expect(200, close(club, item, 0));
		assertThat(closed.path("status").asString()).isEqualTo("CLOSED");
		assertThat(closed.path("closedOn").asString()).isEqualTo(LocalDate.now(ClockConfig.ZONE).toString());
		assertThat(closed.path("allowedActions").size()).isZero();
		assertThat(code(422, close(club, item, 1))).isEqualTo("INVALID_TRANSITION");
		assertThat(code(422, club.president.send("PATCH", item, details("Nội dung", 1L)))).isEqualTo("DEPARTMENT_CLOSED");

		expect(201, club.president.send("POST", path, details("Nội dung", null)));
		assertThat(names(expect(200, club.member.send("GET", path + "?status=CLOSED", null)))).containsExactly("Nội dung");
		assertThat(names(expect(200, club.member.send("GET", path + "?status=ACTIVE", null)))).containsExactly("Nội dung");
	}

	@Test
	void concurrentCreatesOfTheSameNameLeaveOneDepartment() throws Exception {
		var club = club();
		var gate = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			Callable<Integer> create = () -> {
				gate.await();
				return club.president.send("POST", club.departments(), details("Nội dung", null)).statusCode();
			};
			var first = executor.submit(create);
			var second = executor.submit(create);
			gate.countDown();
			assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
				.containsExactlyInAnyOrder(201, 400);
		}
		assertThat(names(expect(200, club.president.send("GET", club.departments(), null)))).containsExactly("Nội dung");
	}

	private Club club() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		var president = signUp("dept-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		String id = expect(201, president.send("POST", "/clubs", """
			{"name": "CLB Ban %s", "shortName": "CB", "field": "Học thuật", "description": "Câu lạc bộ thử quản lý ban."}
			""".formatted(marker))).path("id").asString();
		var club = new Club(id, president, signUp("dept-an-" + marker + "@example.com", "Nguyễn Văn An"),
			signUp("dept-binh-" + marker + "@example.com", "Đỗ Thị Bình"),
			signUp("dept-outsider-" + marker + "@example.com", "Hoàng Người Ngoài"));
		for (var session : List.of(club.member, club.adviser)) {
			memberships.saveAndFlush(Membership.founder(UUID.fromString(id), accountId(session),
				LocalDate.now(ClockConfig.ZONE).minusDays(30)));
		}
		return club;
	}

	private void moveInto(Club club, Session person, String departmentId) {
		assertThat(jdbc.update("update membership set main_department_id = ? where club_id = ? and account_id = ?",
			departmentId == null ? null : UUID.fromString(departmentId), UUID.fromString(club.id), accountId(person)))
			.isEqualTo(1);
	}

	private JsonNode assign(Club club, String role, String roleId, Session holder, String departmentId, LocalDate startOn)
			throws Exception {
		var term = terms.findCurrent(UUID.fromString(club.id)).orElseThrow();
		return expect(201, club.president.send("POST", "/clubs/" + club.id + "/positions", """
			{"userId": "%s", "role": "%s", "roleId": %s, "scopeId": "%s", "startOn": "%s", "endOn": "%s"}
			""".formatted(accountId(holder), role, roleId == null ? "null" : "\"" + roleId + "\"", departmentId, startOn,
			term.endOn())));
	}

	private void revoke(Club club, JsonNode position) throws Exception {
		expect(200, club.president.send("POST", "/clubs/" + club.id + "/positions/" + position.path("id").asString()
			+ "/revocation", """
			{"reason": "Kết thúc phân công", "handoverOn": "%s", "version": %d}
			""".formatted(LocalDate.now(ClockConfig.ZONE), position.path("version").asLong())));
	}

	private HttpResponse<String> close(Club club, String item, long version) throws Exception {
		return club.president.send("POST", item + "/transitions", closing(version));
	}

	private static String closing(long version) {
		return "{\"action\": \"CLOSE\", \"reason\": \"Sáp nhập hai ban\", \"version\": %d}".formatted(version);
	}

	private static String details(String name, Long version) {
		return "{\"name\": \"%s\", \"description\": \"\", \"version\": %s}".formatted(name, version);
	}

	private JsonNode expect(int status, HttpResponse<String> response) {
		assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
		return json.readTree(response.body());
	}

	private String code(int status, HttpResponse<String> response) {
		return expect(status, response).path("code").asString();
	}

	private static List<String> names(JsonNode departments) {
		var names = new ArrayList<String>();
		departments.forEach(row -> names.add(row.path("name").asString()));
		return names;
	}

	private static List<String> texts(JsonNode values) {
		var texts = new ArrayList<String>();
		values.forEach(value -> texts.add(value.asString()));
		return texts;
	}

	private UUID accountId(Session session) {
		return accounts.findByEmailIgnoreCase(session.email).orElseThrow().getId();
	}

	private Session signUp(String email, String fullName) throws Exception {
		var session = new Session(email);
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

	private record Club(String id, Session president, Session member, Session adviser, Session outsider) {

		private String departments() {
			return "/clubs/" + id + "/departments";
		}

	}

	private final class Session {

		private final String email;
		private final CookieManager cookies = new CookieManager();
		private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

		private Session(String email) {
			this.email = email;
		}

		private HttpResponse<String> send(String method, String path, String body) throws Exception {
			var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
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

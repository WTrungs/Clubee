package com.clubee.server.modules.report;

import static org.assertj.core.api.Assertions.assertThat;

import com.clubee.server.StudentFixtures;
import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.config.ClockConfig;
import com.clubee.server.modules.account.entity.Account;
import com.clubee.server.modules.account.repository.AccountRepository;
import com.clubee.server.modules.file.service.InMemoryObjectStoreConfig;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.org.api.PositionRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.UUID;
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
class ReportFlowIT {
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

	@LocalServerPort
	private int port;

	@Autowired
	private AccountRepository accountRepository;

	@Autowired
	private MembershipRepository membershipRepository;

	@Autowired
	private PositionAssignmentRepository positionRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void clubPeriodsForBoardAndDepartmentLeadsAndHistoryKeepsLeftClubs() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("report-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		Session head = signUp("report-head-" + marker + "@example.com", "Đặng Trưởng Ban");
		Session member = signUp("report-member-" + marker + "@example.com", "Nguyễn Văn An");
		Session outsider = signUp("report-outsider-" + marker + "@example.com", "Người Ngoài");
		String clubId = createClub(president, "CLB Báo Cáo " + marker);
		UUID club = UUID.fromString(clubId);
		join(club, head, PositionRole.DEPARTMENT_HEAD, ScopeType.DEPARTMENT);
		join(club, member, null, null);
		String periods = "/clubs/" + clubId + "/report-periods";

		assertThat(json(president.send("GET", periods, null)).path("months").size()).isEqualTo(12);
		assertThat(json(head.send("GET", periods, null)).path("months").size()).isEqualTo(12);
		JsonNode denied = json(member.send("GET", periods, null));
		assertThat(denied.path("code").asString()).isEqualTo("FORBIDDEN");
		assertThat(denied.path("detail").asString()).isEqualTo("Chỉ ban chủ nhiệm, trưởng ban và phó ban xem được báo cáo.");
		assertThat(json(outsider.send("GET", periods, null)).path("code").asString()).isEqualTo("NOT_A_MEMBER");
		assertThat(outsider.send("GET", "/clubs/" + UUID.randomUUID() + "/report-periods", null).statusCode())
			.isEqualTo(404);

		String formerId = createClub(member, "CLB Cũ " + marker);
		jdbcTemplate.update("UPDATE membership SET status = 'LEFT', left_on = ? WHERE club_id = ? AND account_id = ?",
			LocalDate.now(ClockConfig.ZONE), UUID.fromString(formerId), UUID.fromString(accountId(member)));
		JsonNode history = json(member.send("GET", "/me/club-history", null));
		assertThat(history.size()).isEqualTo(2);
		assertThat(history.get(0).path("clubId").asString()).isEqualTo(clubId);
		assertThat(history.get(0).path("status").asString()).isEqualTo("ACTIVE");
		assertThat(history.get(0).path("departmentName").isNull()).isTrue();
		assertThat(history.get(0).path("leftOn").isNull()).isTrue();
		assertThat(history.get(1).path("clubName").asString()).isEqualTo("CLB Cũ " + marker);
		assertThat(history.get(1).path("status").asString()).isEqualTo("LEFT");
		assertThat(history.get(1).path("leftOn").asString()).isEqualTo(LocalDate.now(ClockConfig.ZONE).toString());
		assertThat(json(outsider.send("GET", "/me/club-history", null)).size()).isZero();
	}

	private String createClub(Session owner, String name) throws Exception {
		HttpResponse<String> created = owner.send("POST", "/clubs", """
			{"name": "%s", "shortName": "BC", "field": "Học thuật", "description": "Câu lạc bộ thử báo cáo."}
			""".formatted(name));
		assertThat(created.statusCode()).isEqualTo(201);
		return json(created).path("id").asString();
	}

	private String accountId(Session session) {
		return accountRepository.findByEmailIgnoreCase(session.email).orElseThrow().getId().toString();
	}

	private void join(UUID clubId, Session session, PositionRole role, ScopeType scopeType) {
		Account account = accountRepository.findByEmailIgnoreCase(session.email).orElseThrow();
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		membershipRepository.saveAndFlush(Membership.founder(clubId, account.getId(), today));
		if (role != null) {
			positionRepository.saveAndFlush(com.clubee.server.modules.org.TestPositionFixtures.standing(fixtureJdbc, fixtureRoles, fixtureTerms, clubId, account.getId(), role,
				scopeType, scopeType == ScopeType.CLUB ? clubId : UUID.randomUUID(), today));
		}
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
	@Autowired private org.springframework.jdbc.core.JdbcTemplate fixtureJdbc;
	@Autowired private com.clubee.server.modules.org.repository.ClubRoleRepository fixtureRoles;
	@Autowired private com.clubee.server.modules.term.api.TermApi fixtureTerms;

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

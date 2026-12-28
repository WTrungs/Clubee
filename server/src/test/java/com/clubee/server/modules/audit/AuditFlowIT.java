package com.clubee.server.modules.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.io.ByteArrayInputStream;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
class AuditFlowIT {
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
	void financeAndContributionWritesAreLoggedAndBoardReadsAndExportsThem() throws Exception {
		String marker = UUID.randomUUID().toString().substring(0, 8);
		Session president = signUp("audit-president-" + marker + "@example.com", "Lê Chủ Nhiệm");
		Session treasurer = signUp("audit-treasurer-" + marker + "@example.com", "Võ Thủ Quỹ");
		Session member = signUp("audit-member-" + marker + "@example.com", "Nguyễn Văn An");
		Session outsider = signUp("audit-outsider-" + marker + "@example.com", "Người Ngoài");
		HttpResponse<String> created = president.send("POST", "/clubs", """
			{"name": "CLB Nhật Ký %s", "shortName": "NK", "field": "Học thuật", "description": "Câu lạc bộ thử nhật ký."}
			""".formatted(marker));
		assertThat(created.statusCode()).isEqualTo(201);
		String clubId = json(created).path("id").asString();
		UUID club = UUID.fromString(clubId);
		join(club, treasurer, PositionRole.TREASURER);
		join(club, member, null);
		String base = "/clubs/" + clubId;

		String fundId = json(member.send("GET", base + "/funds", null)).path("content").get(0).path("id").asString();
		assertThat(treasurer.send("POST", base + "/transactions", """
			{"fundId": "%s", "type": "INCOME", "amount": 500000, "category": "SPONSORSHIP", "description": "Tài trợ",
			 "occurredOn": "%s", "attachmentIds": []}
			""".formatted(fundId, LocalDate.now(ClockConfig.ZONE))).statusCode()).isEqualTo(201);
		JsonNode proposal = json(treasurer.send("POST", base + "/transactions", """
			{"fundId": "%s", "type": "EXPENSE", "amount": 400000, "category": "EQUIPMENT", "description": "Mua dây đàn",
			 "attachmentIds": []}
			""".formatted(fundId)));
		String proposalId = proposal.path("id").asString();
		assertThat(president.send("POST", base + "/transactions/" + proposalId + "/transitions",
			"{\"action\": \"REJECT\", \"version\": %d, \"reason\": \"Thiếu báo giá\"}".formatted(
				proposal.path("version").asLong())).statusCode()).isEqualTo(200);
		assertThat(president.send("POST", base + "/contribution-adjustments", """
			{"userId": "%s", "points": 5, "reason": "Hỗ trợ trực sự kiện"}
			""".formatted(accountId(member))).statusCode()).isEqualTo(201);
		assertThat(president.download(base + "/contribution-report/export?format=xlsx&period=MONTH&key="
			+ YearMonth.now(ClockConfig.ZONE)).statusCode()).isEqualTo(200);

		assertThat(json(outsider.send("GET", base + "/audit-logs", null)).path("code").asString())
			.isEqualTo("NOT_A_MEMBER");
		JsonNode denied = json(member.send("GET", base + "/audit-logs", null));
		assertThat(denied.path("code").asString()).isEqualTo("FORBIDDEN");
		assertThat(denied.path("detail").asString()).isEqualTo("Chỉ ban chủ nhiệm được xem nhật ký thao tác.");

		JsonNode page = json(president.send("GET", base + "/audit-logs", null));
		assertThat(page.path("totalElements").asInt()).isEqualTo(6);
		assertThat(page.path("size").asInt()).isEqualTo(50);
		assertThat(actions(page)).containsExactly("EXPORT_REPORT", "ADJUST_CONTRIBUTION", "CHANGE_TRANSACTION_STATUS",
			"CREATE_TRANSACTION", "CREATE_TRANSACTION", "GRANT_ROLE");
		JsonNode export = page.path("content").get(0);
		assertThat(export.path("actor").path("fullName").asString()).isEqualTo("Lê Chủ Nhiệm");
		assertThat(export.path("after").path("report").asString()).isEqualTo("Báo cáo điểm đóng góp");
		assertThat(export.path("after").path("format").asString()).isEqualTo("XLSX");
		JsonNode adjust = page.path("content").get(1);
		assertThat(adjust.path("objectType").asString()).isEqualTo("CONTRIBUTION");
		assertThat(adjust.path("objectLabel").asString()).isEqualTo("Nguyễn Văn An");
		assertThat(adjust.path("after").path("points").asInt()).isEqualTo(5);
		JsonNode rejection = page.path("content").get(2);
		assertThat(rejection.path("objectId").asString()).isEqualTo(proposalId);
		assertThat(rejection.path("objectLabel").asString()).isEqualTo("Khoản chi 400.000 đ ở Quỹ chung: Mua dây đàn");
		assertThat(rejection.path("before").path("status").asString()).isEqualTo("PROPOSED");
		assertThat(rejection.path("after").path("status").asString()).isEqualTo("REJECTED");
		assertThat(rejection.path("reason").asString()).isEqualTo("Thiếu báo giá");
		assertThat(rejection.path("names").isObject()).isTrue();

		assertThat(json(president.send("GET", base + "/audit-logs?objectType=TRANSACTION", null))
			.path("totalElements").asInt()).isEqualTo(3);
		assertThat(json(president.send("GET", base + "/audit-logs?actorId=" + accountId(treasurer), null))
			.path("totalElements").asInt()).isEqualTo(2);
		assertThat(json(president.send("GET", base + "/audit-logs?objectId=" + proposalId, null))
			.path("totalElements").asInt()).isEqualTo(2);
		String today = LocalDate.now(ClockConfig.ZONE).toString();
		assertThat(json(president.send("GET", base + "/audit-logs?from=" + today + "&to=" + today, null))
			.path("totalElements").asInt()).isEqualTo(6);
		HttpResponse<String> badFilter = president.send("GET", base + "/audit-logs?objectType=FOO&from=2026-02-30",
			null);
		assertThat(badFilter.statusCode()).isEqualTo(400);
		assertThat(json(badFilter).path("errors").toString()).contains("objectType", "from");

		JsonNode actors = json(president.send("GET", base + "/audit-log-actors", null));
		assertThat(actors.findValuesAsString("fullName")).containsExactly("Lê Chủ Nhiệm", "Võ Thủ Quỹ");
		assertThat(json(president.send("GET", base + "/audit-log-actors?q=vo", null)).size()).isEqualTo(1);

		HttpResponse<byte[]> xlsx = president.download(base + "/audit-logs/export?format=xlsx&objectType=TRANSACTION");
		assertThat(xlsx.statusCode()).isEqualTo(200);
		assertThat(xlsx.headers().firstValue("Content-Disposition").orElseThrow()).contains("nhat-ky-clb-nhat-ky-");
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx.body()))) {
			XSSFSheet sheet = workbook.getSheet("Nhật ký");
			assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Mọi thời điểm - 3 dòng");
			assertThat(sheet.getRow(4).getCell(4).getStringCellValue()).isEqualTo("Trạng thái: Chờ duyệt → Bị từ chối");
			assertThat(sheet.getLastRowNum()).isEqualTo(6);
		}
		JsonNode afterExport = json(president.send("GET", base + "/audit-logs", null));
		assertThat(afterExport.path("totalElements").asInt()).isEqualTo(7);
		assertThat(afterExport.path("content").get(0).path("after").path("report").asString())
			.isEqualTo("Nhật ký thao tác");

		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE audit_log SET reason = 'sửa' WHERE club_id = ?", club))
			.hasMessageContaining("audit_log");
		assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM audit_log WHERE club_id = ?", club))
			.hasMessageContaining("audit_log");
		assertThatThrownBy(() -> jdbcTemplate.execute("TRUNCATE audit_log")).hasMessageContaining("audit_log");
	}

	private static List<String> actions(JsonNode page) {
		List<String> actions = new ArrayList<>();
		page.path("content").forEach(entry -> actions.add(entry.path("action").asString()));
		return actions;
	}

	private String accountId(Session session) {
		return accountRepository.findByEmailIgnoreCase(session.email).orElseThrow().getId().toString();
	}

	private void join(UUID clubId, Session session, PositionRole role) {
		Account account = accountRepository.findByEmailIgnoreCase(session.email).orElseThrow();
		LocalDate today = LocalDate.now(ClockConfig.ZONE);
		membershipRepository.saveAndFlush(Membership.founder(clubId, account.getId(), today));
		if (role != null) {
			positionRepository.saveAndFlush(com.clubee.server.modules.org.TestPositionFixtures.standing(fixtureJdbc, fixtureRoles, fixtureTerms, clubId, account.getId(), role,
				ScopeType.CLUB, clubId, today));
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

		HttpResponse<byte[]> download(String path) throws Exception {
			return client.send(request(path).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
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
